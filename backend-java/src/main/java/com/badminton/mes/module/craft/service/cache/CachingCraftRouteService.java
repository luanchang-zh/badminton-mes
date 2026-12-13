package com.badminton.mes.module.craft.service.cache;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.badminton.mes.common.cache.MemcachedCacheClient;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.SetUtils;
import com.badminton.mes.common.core.PageResult;
import com.badminton.mes.module.craft.controller.vo.CraftRouteChangeLogPageReqVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteChangeLogRespVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteNewVersionReqVO;
import com.badminton.mes.module.craft.controller.vo.CraftRoutePageReqVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteProductRespVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteRespVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteSaveReqVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteStatusReqVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteUpdateReqVO;
import com.badminton.mes.module.craft.service.CraftRouteService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 工艺路线缓存装饰器：为路线详情与产品默认路线加读缓存，写后失效。
 *
 * <p><b>为什么这两条路径值得缓存：</b>
 * <ul>
 *   <li>{@link #getRoute(Long)}：路线详情页与各类引用的基础查询，按主键访问、命中集中；</li>
 *   <li>{@link #getDefaultRoute(Long)}：生产模块每次下发工单都要按产品查默认路线，
 *       是全链路最典型的高频只读热点，且同一产品的默认路线在两次版本切换之间完全不变。</li>
 * </ul>
 * 分页与变更日志不缓存：筛选条件组合多、命中率低，且写后需全量失效，收益不抵复杂度。
 *
 * <p><b>失效策略（这块最容易出错）：</b>
 * 写操作影响的缓存键不止一个，必须按操作类型分别处理：
 * <ul>
 *   <li>改/删/审核/停用某个路线：失效【该路线详情】；</li>
 *   <li>审核生效会切换产品默认路线：失效【该路线详情】+【其适用的全部产品的默认路线】；</li>
 *   <li>停用会清除默认标记：失效【该路线详情】+【其适用的全部产品的默认路线】。</li>
 * </ul>
 * <b>注意一条路线可适用多个产品</b>（{@code products} 是列表），
 * 因此不能只失效单个产品的默认路线键，必须遍历该路线全部适用产品。
 * 若只删详情不删默认路线缓存，会出现「详情页已是新版本、但下工单仍用旧路线」的诡异现象——
 * 这是双键缓存最容易漏掉的一环。
 *
 * <p><b>为什么失效必须 afterCommit：</b>与产品主档同理，事务提交前删缓存会被并发读
 * 用旧值回填，导致 TTL 内持续不一致。
 *
 * <p>开关 {@code mes.cache.memcached.enabled=false} 时本类不装配，
 * 原 {@code CraftRouteServiceImpl} 作为唯一实现。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Service
@Primary
@ConditionalOnProperty(
        name = "mes.cache.memcached.enabled",
        havingValue = "true")
public class CachingCraftRouteService implements CraftRouteService {

    /** 真实业务实现，缓存只做旁路。 */
    private final CraftRouteService delegate;

    /** 缓存客户端；关闭开关时本类不装配，因此这里一定是真实实现。 */
    private final MemcachedCacheClient cacheClient;

    /**
     * 构造缓存装饰器。
     *
     * @param craftRouteService 真实工艺路线服务
     * @param cacheClient 缓存客户端
     */
    public CachingCraftRouteService(CraftRouteService craftRouteService,
                                    MemcachedCacheClient cacheClient) {
        this.delegate = craftRouteService;
        this.cacheClient = cacheClient;
    }

    /**
     * 创建草稿路线：新 ID 尚无缓存，直接透传。
     *
     * @param reqVO 创建请求
     * @return 新路线主键
     */
    @Override
    public Long createRoute(CraftRouteSaveReqVO reqVO) {
        return delegate.createRoute(reqVO);
    }

    /**
     * 修改草稿路线后失效该路线详情。
     *
     * @param id 路线主键
     * @param reqVO 修改请求
     */
    @Override
    public void updateRoute(Long id, CraftRouteUpdateReqVO reqVO) {
        delegate.updateRoute(id, reqVO);
        evictAfterCommit(List.of(CraftRouteCacheKeyConstants.routeDetailKey(id)));
    }

    /**
     * 删除草稿路线后失效该路线详情。
     *
     * @param id 路线主键
     * @param expectedVersion 客户端读取时的版本号
     */
    @Override
    public void deleteRoute(Long id, Integer expectedVersion) {
        delegate.deleteRoute(id, expectedVersion);
        evictAfterCommit(List.of(CraftRouteCacheKeyConstants.routeDetailKey(id)));
    }

    /**
     * 审核路线生效：该路线详情失效，且默认路线可能已切换到它。
     *
     * <p>审核会把本路线设为适用产品的默认路线，因此产品的
     * {@code defaultRouteKey} 必须失效——否则下工单仍会读到旧默认路线。
     *
     * @param id 路线主键
     * @param reqVO 审核请求
     */
    @Override
    public void approveRoute(Long id, CraftRouteStatusReqVO reqVO) {
        // 分别收集审核前/后关联键并求并集，防止聚合改写后漏删新增或移除产品的默认路线缓存。
        Set<String> beforeKeys = collectKeysToEvict(id);
        delegate.approveRoute(id, reqVO);
        Set<String> afterKeys = collectKeysToEvict(id);
        evictAfterCommit(new ArrayList<>(SetUtils.union(beforeKeys, afterKeys)));
    }

    /**
     * 停用路线：该路线详情与其产品的默认路线都需失效。
     *
     * <p>停用会清除默认路线标记，若不失效 {@code defaultRouteKey}，
     * 下工单会继续命中已停用的路线。
     *
     * @param id 路线主键
     * @param reqVO 停用请求
     */
    @Override
    public void disableRoute(Long id, CraftRouteStatusReqVO reqVO) {
        Set<String> beforeKeys = collectKeysToEvict(id);
        delegate.disableRoute(id, reqVO);
        Set<String> afterKeys = collectKeysToEvict(id);
        evictAfterCommit(new ArrayList<>(SetUtils.union(beforeKeys, afterKeys)));
    }

    /**
     * 基于旧版本克隆新版本：新路线 ID 尚无缓存，直接透传。
     *
     * @param id 源路线主键
     * @param reqVO 新版本请求
     * @return 新版本路线主键
     */
    @Override
    public Long createRouteVersion(Long id, CraftRouteNewVersionReqVO reqVO) {
        return delegate.createRouteVersion(id, reqVO);
    }

    /**
     * 查询路线详情，优先命中缓存。
     *
     * @param id 路线主键
     * @return 路线详情
     */
    @Override
    public CraftRouteRespVO getRoute(Long id) {
        return cacheClient.getOrLoad(
                CraftRouteCacheKeyConstants.routeDetailKey(id),
                CraftRouteRespVO.class,
                CraftRouteCacheKeyConstants.ROUTE_DETAIL_TTL,
                () -> delegate.getRoute(id));
    }

    /**
     * 分页查询不缓存，直接透传。
     *
     * @param reqVO 分页查询请求
     * @return 路线分页结果
     */
    @Override
    public PageResult<CraftRouteRespVO> getRoutePage(CraftRoutePageReqVO reqVO) {
        return delegate.getRoutePage(reqVO);
    }

    /**
     * 查询产品默认路线，优先命中缓存。
     *
     * <p>这是全链路最高频的读路径之一：每次下发工单都要按产品取默认路线。
     *
     * @param productId 产品主键
     * @return 默认路线详情
     */
    @Override
    public CraftRouteRespVO getDefaultRoute(Long productId) {
        return cacheClient.getOrLoad(
                CraftRouteCacheKeyConstants.defaultRouteKey(productId),
                CraftRouteRespVO.class,
                CraftRouteCacheKeyConstants.DEFAULT_ROUTE_TTL,
                () -> delegate.getDefaultRoute(productId));
    }

    /**
     * 分页查询变更日志不缓存，直接透传。
     *
     * @param id 路线主键
     * @param reqVO 分页请求
     * @return 变更日志分页结果
     */
    @Override
    public PageResult<CraftRouteChangeLogRespVO> getRouteChangeLogPage(
            Long id, CraftRouteChangeLogPageReqVO reqVO) {
        return delegate.getRouteChangeLogPage(id, reqVO);
    }

    /**
     * 组装「路线详情 + 该路线适用的全部产品默认路线」待失效键。
     *
     * <p>在写操作【之前】调用：审核/停用会修改聚合结构，
     * 事后取详情可能拿不到原来的产品关联，导致漏删默认路线缓存。
     *
     * <p>刻意吞掉异常：解析失败只会让默认路线缓存多存活到 TTL 到期，
     * 不会造成数据错误；若此处抛异常则中断正常写操作，得不偿失。
     *
     * @param routeId 路线主键
     * @return 待失效键列表，至少包含该路线详情键
     */
    private Set<String> collectKeysToEvict(Long routeId) {
        Set<String> keys = SetUtils.orderedSet(new LinkedHashSet<>());
        keys.add(CraftRouteCacheKeyConstants.routeDetailKey(routeId));
        try {
            CraftRouteRespVO route = delegate.getRoute(routeId);
            if (route != null) {
                for (CraftRouteProductRespVO product : CollectionUtils.emptyIfNull(route.getProducts())) {
                    if (product != null && product.getProductId() != null) {
                        keys.add(CraftRouteCacheKeyConstants.defaultRouteKey(product.getProductId()));
                    }
                }
            }
        } catch (Exception exception) {
            // 只影响默认路线缓存的失效范围，不影响主流程。
        }
        return keys;
    }

    /**
     * 在主事务提交后批量删除缓存键。
     *
     * <p>无事务上下文（直接调用、单测）时立即删除：此时代码已执行完毕，
     * 不存在「回滚导致误删」的顾虑。
     *
     * @param cacheKeys 待删除的缓存键
     */
    private void evictAfterCommit(List<String> cacheKeys) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cacheKeys.forEach(cacheClient::delete);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cacheKeys.forEach(cacheClient::delete);
            }
        });
    }
}
