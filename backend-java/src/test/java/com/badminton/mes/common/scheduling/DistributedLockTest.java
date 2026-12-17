package com.badminton.mes.common.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;

import com.badminton.mes.module.andon.service.AndonEventService;
import com.badminton.mes.module.andon.service.AndonTimeoutScheduler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

class DistributedLockTest {

    @Test
    @DisplayName("分布式锁关闭时直接返回本地直通令牌且不访问 Redis")
    void bypassesRedisWhenDisabled() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        DistributedLock lock = new DistributedLock(redisTemplate, false);

        Optional<String> token = lock.tryLock("mes:lock:test", Duration.ofSeconds(30));
        assertThat(token).contains(DistributedLock.LOCAL_BYPASS_TOKEN);
        assertThat(lock.unlock("mes:lock:test", token.get())).isTrue();
        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    @DisplayName("分布式锁开启时使用 SET NX PX 抢锁并在完成后执行 Lua 原子解锁")
    @SuppressWarnings("unchecked")
    void acquiresAndUnlocksAtomicallyWhenEnabled() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(eq("mes:lock:andon:timeout"), anyString(), eq(Duration.ofSeconds(50))))
                .thenReturn(true, false);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(1L);

        DistributedLock lock = new DistributedLock(redisTemplate, true);
        AndonEventService eventService = mock(AndonEventService.class);
        AndonTimeoutScheduler scheduler = new AndonTimeoutScheduler(eventService, lock);

        // 第一轮抢锁成功，执行扫描并解锁
        scheduler.processTimeoutEvents();
        verify(eventService).processTimeoutEvents();
        verify(redisTemplate).execute(any(RedisScript.class), anyList(), anyString());

        // 第二轮模拟另一实例抢锁失败，跳过扫描
        scheduler.processTimeoutEvents();
        verify(eventService, org.mockito.Mockito.times(1)).processTimeoutEvents();
    }
}
