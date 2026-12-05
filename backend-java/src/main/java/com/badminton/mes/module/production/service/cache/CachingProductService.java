package com.badminton.mes.module.production.service.cache;

import com.badminton.mes.common.cache.MemcachedCacheClient;
import com.badminton.mes.common.core.PageResult;
import com.badminton.mes.module.production.controller.vo.ProductPageReqVO;
import com.badminton.mes.module.production.controller.vo.ProductRespVO;
import com.badminton.mes.module.production.controller.vo.ProductSaveReqVO;
import com.badminton.mes.module.production.controller.vo.ProductUpdateReqVO;
import com.badminton.mes.module.production.controller.vo.ProductionStatusReqVO;
import com.badminton.mes.module.production.service.ProductService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 产品主档缓存装饰器：在真实服务外层加一层读缓存与写失效。
 *
 * <p><b>为什么用装饰器而不是改 {@link com.badminton.mes.module.production.service.impl.ProductServiceImpl}：</b>
 * 缓存是纯附加能力，混进业务实现会让「校验/事务/落库」与「缓存读写」纠缠在一起，
 * 也让本来清晰的单测需要额外 mock 缓存。装饰器把关注点隔离在独立类中，
 * 关闭开关时整类不装配，原实现的行为一字不改。
 *
 * <p><b>为什么只缓存 {@code getProduct} 而不缓存分页：</b>
 * 分页查询的筛选条件组合极多（产品类型、车间、关键字、状态…），
 * 每个组合一个 Key，命中率随条件维度指数衰减，且写操作后需要全量失效，
 * 收益低于复杂度。精确 ID 查询是高频且稳定的热点，才值得缓存。
 *
 * <p><b>为什么写操作必须 afterCommit 失效：</b>事务提交前删除缓存，
 * 并发的读请求会把数据库旧值重新回填，导致缓存在 TTL 内持续不一致。
 * 只有主事务真正提交后才失效，才能保证「提交后的读」不会读到旧值。
 *
 * <p>开关 {@code mes.cache.memcached.enabled=false} 时不装配本装饰器，
 * {@code ProductServiceImpl} 直接作为 {@code ProductService} 的唯一实现。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@Service
@Primary
@ConditionalOnProperty(
        name = "mes.cache.memcached.enabled",
        havingValue = "true")
public class CachingProductService implements ProductService {

    /** 真实业务实现，缓存只做旁路。 */
    private final ProductService delegate;

    /** 缓存客户端；关闭开关时本类不会装配，因此这里一定是真实实现。 */
    private final MemcachedCacheClient cacheClient;

    /**
     * 构造缓存装饰器。
     *
     * @param productService 真实产品服务
     * @param cacheClient 缓存客户端
     */
    public CachingProductService(ProductService productService, MemcachedCacheClient cacheClient) {
        this.delegate = productService;
        this.cacheClient = cacheClient;
    }

    /**
     * 读取产品详情，优先命中缓存。
     *
     * <p>{@link com.badminton.mes.module.production.service.cache.ProductCacheKeyConstants#PRODUCT_DETAIL_TTL}
     * 由统一常量控制，避免调用点各自传 TTL 造成口径不一。
     *
     * @param id 产品主键
     * @return 产品详情
     */
    @Override
    public ProductRespVO getProduct(Long id) {
        String key = ProductCacheKeyConstants.productDetailKey(id);
        return cacheClient.getOrLoad(key, ProductRespVO.class,
                ProductCacheKeyConstants.PRODUCT_DETAIL_TTL,
                () -> delegate.getProduct(id));
    }

    /**
     * 分页查询不缓存，直接透传。
     *
     * @param reqVO 分页筛选条件
     * @return 分页结果
     */
    @Override
    public PageResult<ProductRespVO> getProductPage(ProductPageReqVO reqVO) {
        return delegate.getProductPage(reqVO);
    }

    /**
     * 创建产品：无既有缓存需要失效，直接透传。
     *
     * @param reqVO 创建请求
     * @return 新产品主键
     */
    @Override
    public Long createProduct(ProductSaveReqVO reqVO) {
        return delegate.createProduct(reqVO);
    }

    /**
     * 更新产品后失效对应缓存。
     *
     * @param id 产品主键
     * @param reqVO 更新请求
     */
    @Override
    public void updateProduct(Long id, ProductUpdateReqVO reqVO) {
        delegate.updateProduct(id, reqVO);
        evictAfterCommit(id);
    }

    /**
     * 删除产品后失效对应缓存。
     *
     * @param id 产品主键
     * @param version 乐观锁版本
     */
    @Override
    public void deleteProduct(Long id, Integer version) {
        delegate.deleteProduct(id, version);
        evictAfterCommit(id);
    }

    /**
     * 变更产品状态后失效对应缓存。
     *
     * @param id 产品主键
     * @param reqVO 状态变更请求
     */
    @Override
    public void updateProductStatus(Long id, ProductionStatusReqVO reqVO) {
        delegate.updateProductStatus(id, reqVO);
        evictAfterCommit(id);
    }

    /**
     * 在主事务提交后删除缓存。
     *
     * <p>无事务上下文（直接调用、单测）时立即删除：此时代码已经执行完毕，
     * 不存在「回滚导致误删」的顾虑。
     *
     * @param id 产品主键
     */
    private void evictAfterCommit(Long id) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cacheClient.delete(ProductCacheKeyConstants.productDetailKey(id));
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cacheClient.delete(ProductCacheKeyConstants.productDetailKey(id));
            }
        });
    }
}
