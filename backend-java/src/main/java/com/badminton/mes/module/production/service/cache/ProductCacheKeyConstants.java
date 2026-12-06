package com.badminton.mes.module.production.service.cache;

import java.time.Duration;

/**
 * 产品主档缓存 Key 常量。
 *
 * <p>Key 统一以 {@code mes:cache:production:product} 开头，与 Redis 会话 Key
 * （{@code mes:system:login:*}）区分开：Memcached 与 Redis 是两个独立实例，
 * 前缀只用于人工排查时快速识别归属，不承担命名空间隔离作用。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
public final class ProductCacheKeyConstants {

    /** 产品详情 Key 模板，参数为产品主键。 */
    private static final String PRODUCT_DETAIL = "mes:cache:production:product:%d";

    /**
     * 产品详情缓存 TTL。
     *
     * <p>取 10 分钟而非更长：产品主档变更频率低，但被工单、BOM、计件规则大量引用，
     * 一旦数据陈旧影响面较广。10 分钟是「命中率」与「陈旧窗口」的折中，
     * 且所有写路径都会主动失效，正常情况不会等到 TTL 到期。
     */
    public static final Duration PRODUCT_DETAIL_TTL = Duration.ofMinutes(10);

    /**
     * 构造产品详情缓存 Key。
     *
     * @param id 产品主键
     * @return 缓存 Key
     */
    public static String productDetailKey(Long id) {
        return String.format(PRODUCT_DETAIL, id);
    }

    private ProductCacheKeyConstants() {
    }
}
