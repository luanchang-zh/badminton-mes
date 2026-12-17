package com.badminton.mes.module.craft.service.cache;

import java.time.Duration;
import java.util.List;

import com.badminton.mes.common.cache.MemcachedCacheClient;
import com.badminton.mes.module.craft.controller.vo.CraftRouteProductRespVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteRespVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteStatusReqVO;
import com.badminton.mes.module.craft.controller.vo.CraftRouteUpdateReqVO;
import com.badminton.mes.module.craft.service.CraftRouteService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 工艺路线缓存装饰器的读缓存与多键失效验证。
 *
 * <p>本类重点覆盖「双键缓存」最容易出错的场景：
 * 一条路线可能适用于多个产品，审核/停用会切换这些产品的默认路线，
 * 因此失效时必须遍历 {@code products} 列表逐个删除默认路线键。
 * 只删详情键会导致「详情页是新版本、下工单仍用旧路线」。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@DisplayName("工艺路线缓存装饰器")
class CachingCraftRouteServiceTest {

    private static final Long ROUTE_ID = 100L;

    private CraftRouteService delegate;

    private MemcachedCacheClient cacheClient;

    private CachingCraftRouteService cachingService;

    @BeforeEach
    void setUp() {
        delegate = mock(CraftRouteService.class);
        cacheClient = mock(MemcachedCacheClient.class);
        cachingService = new CachingCraftRouteService(delegate, cacheClient);
    }

    @AfterEach
    void clearTransaction() {
        // 每个用例必须清理事务同步状态，否则会污染下一个用例的 afterCommit 判断。
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    /**
     * 构造一个适用于指定产品的路线详情。
     *
     * @param productIds 适用产品主键
     * @return 路线详情
     */
    private CraftRouteRespVO routeForProducts(Long... productIds) {
        CraftRouteRespVO route = new CraftRouteRespVO();
        route.setId(ROUTE_ID);
        route.setProducts(java.util.Arrays.stream(productIds).map(productId -> {
            CraftRouteProductRespVO product = new CraftRouteProductRespVO();
            product.setProductId(productId);
            return product;
        }).toList());
        return route;
    }

    @Test
    @DisplayName("读详情把回源函数交给缓存，由缓存决定是否回源")
    void getRouteDelegatesThroughCache() {
        CraftRouteRespVO expected = routeForProducts(1L);
        when(cacheClient.getOrLoad(anyString(), eq(CraftRouteRespVO.class),
                any(Duration.class), any())).thenReturn(expected);

        CraftRouteRespVO actual = cachingService.getRoute(ROUTE_ID);

        assertThat(actual).isSameAs(expected);
        // 缓存命中时不应回源。
        verify(delegate, never()).getRoute(any());
    }

    @Test
    @DisplayName("读默认路线把回源函数交给缓存")
    void getDefaultRouteDelegatesThroughCache() {
        CraftRouteRespVO expected = routeForProducts(2L);
        when(cacheClient.getOrLoad(anyString(), eq(CraftRouteRespVO.class),
                any(Duration.class), any())).thenReturn(expected);

        CraftRouteRespVO actual = cachingService.getDefaultRoute(2L);

        assertThat(actual).isSameAs(expected);
        verify(delegate, never()).getDefaultRoute(any());
    }

    @Test
    @DisplayName("修改路线后只失效该路线详情")
    void updateRouteEvictsDetailOnly() {
        cachingService.updateRoute(ROUTE_ID, new CraftRouteUpdateReqVO());

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
    }

    @Test
    @DisplayName("审核路线后失效详情 + 全部适用产品的默认路线")
    void approveRouteEvictsDetailAndAllDefaultRoutes() {
        // 同一路线适用两个产品，两个默认路线键都必须失效。
        when(delegate.getRoute(ROUTE_ID)).thenReturn(routeForProducts(11L, 12L));

        cachingService.approveRoute(ROUTE_ID, new CraftRouteStatusReqVO());

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
        verify(cacheClient).delete(CraftRouteCacheKeyConstants.defaultRouteKey(11L));
        verify(cacheClient).delete(CraftRouteCacheKeyConstants.defaultRouteKey(12L));
        verify(delegate).approveRoute(eq(ROUTE_ID), any());
    }

    @Test
    @DisplayName("停用路线后失效详情 + 全部适用产品的默认路线")
    void disableRouteEvictsDetailAndAllDefaultRoutes() {
        when(delegate.getRoute(ROUTE_ID)).thenReturn(routeForProducts(21L));

        cachingService.disableRoute(ROUTE_ID, new CraftRouteStatusReqVO());

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
        verify(cacheClient).delete(CraftRouteCacheKeyConstants.defaultRouteKey(21L));
    }

    @Test
    @DisplayName("解析产品失败时仍失效详情，不抛异常")
    void evictsDetailEvenWhenProductLookupFails() {
        // 解析过程抛异常不能中断主业务，也不能漏删详情键。
        when(delegate.getRoute(ROUTE_ID)).thenThrow(new IllegalStateException("模拟查询失败"));

        cachingService.disableRoute(ROUTE_ID, new CraftRouteStatusReqVO());

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
        verify(delegate).disableRoute(eq(ROUTE_ID), any());
    }

    @Test
    @DisplayName("事务中提交前不删缓存，提交后才删")
    void evictsOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();

        cachingService.updateRoute(ROUTE_ID, new CraftRouteUpdateReqVO());

        // 提交前：缓存键必须还在，否则并发读会回填旧值。
        verify(cacheClient, never()).delete(anyString());

        // 手动触发提交回调，模拟事务提交。
        for (TransactionSynchronization synchronization
                : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCommit();
        }

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
    }

    @Test
    @DisplayName("创建新版本不失效旧路线缓存")
    void createRouteVersionDoesNotEvictSourceRoute() {
        cachingService.createRouteVersion(ROUTE_ID, null);

        // 克隆只产生新 ID，源路线的详情与默认路线都不受影响。
        verify(cacheClient, never()).delete(anyString());
    }

    @Test
    @DisplayName("适用产品含重复或空列表时去重且不抛异常，变更前后产品键均求并集失效")
    void approveRouteDeduplicatesAndUnionsBeforeAfterProductKeys() {
        CraftRouteRespVO before = routeForProducts(31L, 31L, 32L);
        CraftRouteRespVO after = routeForProducts(32L, 33L);
        when(delegate.getRoute(ROUTE_ID)).thenReturn(before, after);

        cachingService.approveRoute(ROUTE_ID, new CraftRouteStatusReqVO());

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
        verify(cacheClient).delete(CraftRouteCacheKeyConstants.defaultRouteKey(31L));
        verify(cacheClient).delete(CraftRouteCacheKeyConstants.defaultRouteKey(32L));
        verify(cacheClient).delete(CraftRouteCacheKeyConstants.defaultRouteKey(33L));
    }

    @Test
    @DisplayName("适用产品列表为 null 时安全失效详情")
    void approveRouteWithNullProductsSafelyEvictsDetail() {
        CraftRouteRespVO route = new CraftRouteRespVO();
        route.setId(ROUTE_ID);
        route.setProducts(null);
        when(delegate.getRoute(ROUTE_ID)).thenReturn(route);

        cachingService.approveRoute(ROUTE_ID, new CraftRouteStatusReqVO());

        verify(cacheClient).delete(CraftRouteCacheKeyConstants.routeDetailKey(ROUTE_ID));
    }
}
