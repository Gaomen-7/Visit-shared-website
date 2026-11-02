package com.travelshare.common;

import java.time.Duration;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 操作的统一降级封装（FR-CACHE-01）：Token 黑名单、首页热门缓存与后续 P1 stats 缓存共用。
 *
 * <p>每次操作捕获连接异常并静默降级——Redis 是加速器与即时失效的增强件，不是依赖件。
 * 业务代码不得各自 try-catch：降级策略只在这里说了算。连接失败与读取超时都落在
 * {@link RuntimeException} 捕获范围内（Lettuce 超时最终以命令执行异常暴露）。
 */
@Component
public class RedisCache {

    private static final Logger log = LoggerFactory.getLogger(RedisCache.class);

    private final StringRedisTemplate redis;

    public RedisCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 读字符串；未命中与降级都返回 null，调用方两种情形走同一条回源路径。 */
    public String get(String key) {
        return execute("GET", key, null, () -> redis.opsForValue().get(key));
    }

    /** 带 TTL 写入（秒）。 */
    public void set(String key, String value, long ttlSeconds) {
        execute("SETEX", key, null, () -> {
            redis.opsForValue().set(key, value, Duration.ofSeconds(ttlSeconds));
            return null;
        });
    }

    public void addToSet(String key, String... members) {
        execute("SADD", key, null, () -> {
            redis.opsForSet().add(key, members);
            return null;
        });
    }

    /** 读取 Set 成员；未命中与降级都返回空集。 */
    public Set<String> setMembers(String key) {
        return execute("SMEMBERS", key, Collections.emptySet(), () -> {
            Set<String> members = redis.opsForSet().members(key);
            return members == null ? Collections.emptySet() : members;
        });
    }

    public void removeFromSet(String key, String... members) {
        execute("SREM", key, null, () -> {
            redis.opsForSet().remove(key, (Object[]) members);
            return null;
        });
    }

    /** 剩余 TTL（秒）：键不存在或降级返回 -2，键存在但无过期返回 -1。 */
    public long ttlSeconds(String key) {
        return execute("TTL", key, -2L, () -> {
            Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
            return ttl == null ? -2L : ttl;
        });
    }

    /** 降级策略的唯一执行点：任何命令异常都静默返回降级值，业务代码不各自 try-catch。 */
    private <T> T execute(String op, String key, T degradedValue, Supplier<T> command) {
        try {
            return command.get();
        } catch (RuntimeException e) {
            // 连接异常只记 debug：Redis 停用期间每个请求都会走到这里，warn 会刷屏。
            log.debug("Redis 降级（{} {}）：{}", op, key, e.getMessage());
            return degradedValue;
        }
    }
}
