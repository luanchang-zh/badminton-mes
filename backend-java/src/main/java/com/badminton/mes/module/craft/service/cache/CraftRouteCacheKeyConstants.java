package com.badminton.mes.module.craft.service.cache;

import java.time.Duration;

/**
 * 工艺路线缓存的键与过期时间常量。
 *
 * <p><b>为什么把 Key 前缀和 TTL 集中在这里：</b>
 * 缓存键一旦散落在调用点，极容易出现「写入用一套前缀、删除用另一套」，
 * 结果是失效逻辑静默失效、缓存在 TTL 内持续读旧值。
 * 集中定义后读写删三处引用同一常量，改名时编译器能直接报错。
 *
 * @author 成员 B
 * @date 2026/12/05
 */
public final class CraftRouteCacheKeyConstants {

    /**
     * 路线详情缓存 TTL。
     *
     * <p>取 10 分钟与产品主档保持一致：工艺路线属于「低频变更、高频引用」的基础资料，
     * TTL 过长会让版本切换后的旧路线多存活一段时间，过短则缓存价值不明显。
     * 真正的正确性由「写后 afterCommit 主动失效」保证，TTL 只是兜底。
     */
    public static final Duration ROUTE_DETAIL_TTL = Duration.ofMinutes(10);

    /**
     * 产品默认路线缓存 TTL。
     *
     * <p>与详情 TTL 相同。默认路线由 {@code product_id + 状态 + 默认标记} 定位，
     * 变更时同样由写操作主动失效。
     */
    public static final Duration DEFAULT_ROUTE_TTL = Duration.ofMinutes(10);

    private CraftRouteCacheKeyConstants() {
        // 常量类不允许实例化。
    }

    /**
     * 路线详情的缓存键。
     *
     * @param routeId 路线主键
     * @return 缓存键
     */
    public static String routeDetailKey(Long routeId) {
        return "mes:cache:craft:route:" + routeId;
    }

    /**
     * 产品默认路线的缓存键。
     *
     * @param productId 产品主键
     * @return 缓存键
     */
    public static String defaultRouteKey(Long productId) {
        return "mes:cache:craft:default-route:" + productId;
    }
}
