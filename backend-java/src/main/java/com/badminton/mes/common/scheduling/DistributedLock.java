package com.badminton.mes.common.scheduling;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 基于 Redis {@code SET key token NX PX ttl} + Lua 原子脚本释放的分布式锁组件。
 *
 * <p>受 {@code mes.scheduling.distributed-lock.enabled} 控制（默认 {@code false}），
 * 关闭时返回 {@code LOCAL_BYPASS} 占位令牌，保证单机与无 Redis 测试不受影响。
 */
@Component
public class DistributedLock {

    private static final Logger log = LoggerFactory.getLogger(DistributedLock.class);
    public static final String LOCAL_BYPASS_TOKEN = "LOCAL_BYPASS";

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then "
                    + "return redis.call('del', KEYS[1]) "
                    + "else return 0 end",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final boolean enabled;

    public DistributedLock(
            StringRedisTemplate stringRedisTemplate,
            @Value("${mes.scheduling.distributed-lock.enabled:false}") boolean enabled) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.enabled = enabled;
    }

    /**
     * 尝试获取分布式互斥锁。
     *
     * @param lockKey Redis 锁键
     * @param ttl     锁过期时间
     * @return 抢锁成功返回随机持有者令牌（用于安全释放），失败返回 empty
     */
    public Optional<String> tryLock(String lockKey, Duration ttl) {
        if (!enabled) {
            return Optional.of(LOCAL_BYPASS_TOKEN);
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, token, ttl);
        if (Boolean.TRUE.equals(acquired)) {
            log.debug("[DistributedLock] acquired key={}, ttlMs={}", lockKey, ttl.toMillis());
            return Optional.of(token);
        }
        return Optional.empty();
    }

    /**
     * 仅当当前持锁令牌匹配时原子释放锁，防止误删他实例持有的锁。
     *
     * @param lockKey Redis 锁键
     * @param token   加锁返回的令牌
     * @return 是否成功释放
     */
    public boolean unlock(String lockKey, String token) {
        if (!enabled || LOCAL_BYPASS_TOKEN.equals(token) || StringUtils.isBlank(token)) {
            return true;
        }
        Long deleted = stringRedisTemplate.execute(UNLOCK_SCRIPT, List.of(lockKey), token);
        boolean released = Long.valueOf(1L).equals(deleted);
        log.debug("[DistributedLock] release key={}, released={}", lockKey, released);
        return released;
    }
}
