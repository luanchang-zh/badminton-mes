package com.badminton.mes.module.production.service.cache;

import java.time.Duration;

import com.badminton.mes.common.cache.MemcachedCacheClient;
import com.badminton.mes.module.production.controller.vo.ProductRespVO;
import com.badminton.mes.module.production.service.ProductService;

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
 * 产品缓存装饰器的读缓存与写失效验证。
 *
 * <p>重点验证两件容易出错的事：
 * 一是读走缓存后不再回源；二是写操作必须在**事务提交后**才失效缓存，
 * 提交前失效会被并发读回填旧值，导致 TTL 内持续不一致。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
@DisplayName("产品缓存装饰器")
class CachingProductServiceTest {

    private ProductService delegate;

    private MemcachedCacheClient cacheClient;

    private CachingProductService cachingService;

    @BeforeEach
    void setUp() {
        delegate = mock(ProductService.class);
        cacheClient = mock(MemcachedCacheClient.class);
        cachingService = new CachingProductService(delegate, cacheClient);
    }

    @Test
    @DisplayName("读详情时把回源函数交给缓存，由缓存决定是否回源")
    void getProductDelegatesThroughCache() {
        ProductRespVO expected = new ProductRespVO();
        when(cacheClient.getOrLoad(anyString(), eq(ProductRespVO.class),
                any(Duration.class), any())).thenReturn(expected);

        ProductRespVO actual = cachingService.getProduct(1L);

        assertThat(actual).isSameAs(expected);
        // 缓存命中时不应回源，因此 delegate 未被调用。
        verify(delegate, never()).getProduct(any());
    }

    @Test
    @DisplayName("更新产品后立即失效缓存（无事务上下文）")
    void updateEvictsImmediatelyWithoutTransaction() {
        cachingService.updateProduct(1L, null);

        verify(delegate).updateProduct(eq(1L), any());
        verify(cacheClient).delete(ProductCacheKeyConstants.productDetailKey(1L));
    }

    @Test
    @DisplayName("更新产品在事务中时，提交前不失效、提交后才失效")
    void updateEvictsAfterCommitOnly() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            cachingService.updateProduct(1L, null);

            // 提交前不应删除缓存，否则并发读会把旧值回填。
            verify(cacheClient, never()).delete(anyString());

            // 手动触发 afterCommit 回调。
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            verify(cacheClient).delete(ProductCacheKeyConstants.productDetailKey(1L));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("删除产品后失效缓存")
    void deleteEvictsCache() {
        cachingService.deleteProduct(2L, 1);

        verify(delegate).deleteProduct(2L, 1);
        verify(cacheClient).delete(ProductCacheKeyConstants.productDetailKey(2L));
    }

    @Test
    @DisplayName("改状态后失效缓存")
    void updateStatusEvictsCache() {
        cachingService.updateProductStatus(3L, null);

        verify(delegate).updateProductStatus(eq(3L), any());
        verify(cacheClient).delete(ProductCacheKeyConstants.productDetailKey(3L));
    }

    @Test
    @DisplayName("不同 ID 使用不同的缓存 Key")
    void differentIdsUseDifferentKeys() {
        assertThat(ProductCacheKeyConstants.productDetailKey(1L))
                .isNotEqualTo(ProductCacheKeyConstants.productDetailKey(2L));
    }
}
