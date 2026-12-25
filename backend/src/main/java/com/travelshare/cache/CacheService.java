package com.travelshare.cache;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 统一热点缓存读写工具（P1-3）：
 * <ul>
 *   <li>Cache-Aside：{@link #getOrLoad} 读缓存未命中时回源 loader 并回填，TTL 取 {@code app.cache.ttl-seconds}；</li>
 *   <li>序列化：{@code StringRedisTemplate} + Spring 注入的 {@link ObjectMapper} 存取可读 JSON（支持
 *       {@code LocalDateTime} 等 Java Time 类型），严禁 JDK 二进制序列化；</li>
 *   <li>写后失效：{@link #evictAfterCommit} / {@link #setFlagAfterCommit} 在事务提交后执行，避免「未提交先删、
 *       并发回填旧值」；无事务时立即执行；</li>
 *   <li>异常降级（Fail-Open）：Redis 任何读写异常只记 warn 日志，读返回 null / 标记返回 null / 写与删 no-op，
 *       由调用方自动回源 MySQL，绝不拖垮核心接口。</li>
 * </ul>
 */
@Component
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final CacheProperties properties;

    public CacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper, CacheProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /** 读缓存，未命中（或反序列化失败）时回源 loader 并回填；Redis 异常时直接回源且不回填。 */
    public <T> T getOrLoad(String key, TypeReference<T> type, Supplier<T> loader) {
        String json = readJson(key);
        if (json != null) {
            try {
                T cached = objectMapper.readValue(json, type);
                if (cached != null) {
                    return cached;
                }
            } catch (JsonProcessingException e) {
                log.warn("缓存反序列化失败，回源 MySQL：key={}, err={}", key, e.getOriginalMessage());
            }
        }
        T value = loader.get();
        if (value != null) {
            put(key, value);
        }
        return value;
    }

    /** 写入 JSON 缓存（默认 TTL）。 */
    public void put(String key, Object value) {
        put(key, value, properties.getTtlSeconds());
    }

    /** 写入 JSON 缓存（指定 TTL 秒）。 */
    public void put(String key, Object value, long ttlSeconds) {
        String json;
        try {
            json = objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("缓存序列化失败，跳过写入：key={}, err={}", key, e.getOriginalMessage());
            return;
        }
        try {
            redisTemplate.opsForValue().set(fullKey(key), json, Duration.ofSeconds(ttlSeconds));
        } catch (DataAccessException e) {
            log.warn("Redis 写入失败，已降级跳过：key={}, err={}", key, e.getMessage());
        }
    }

    /** 立即删除若干逻辑键。 */
    public void evict(String... keys) {
        Collection<String> fullKeys = fullKeys(keys);
        if (fullKeys.isEmpty()) {
            return;
        }
        try {
            redisTemplate.delete(fullKeys);
        } catch (DataAccessException e) {
            log.warn("Redis 删除缓存失败，已降级跳过：keys={}, err={}", fullKeys, e.getMessage());
        }
    }

    /** 存在活跃事务时在提交后删除，否则立即删除。 */
    public void evictAfterCommit(String... keys) {
        runAfterCommit(() -> evict(keys));
    }

    /** 设置字符串标记（如禁用账号标记）；存在活跃事务时在提交后写入。 */
    public void setFlagAfterCommit(String key, String value, long ttlSeconds) {
        runAfterCommit(() -> setFlag(key, value, ttlSeconds));
    }

    /** 立即写入字符串标记（指定 TTL 秒）。 */
    public void setFlag(String key, String value, long ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(fullKey(key), value, Duration.ofSeconds(ttlSeconds));
        } catch (DataAccessException e) {
            log.warn("Redis 写入标记失败，已降级跳过：key={}, err={}", key, e.getMessage());
        }
    }

    /**
     * 查询标记是否存在：true=存在，false=不存在，null=Redis 异常（调用方据此决定是否回查数据库兜底）。
     */
    public Boolean hasFlag(String key) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(fullKey(key)));
        } catch (DataAccessException e) {
            log.warn("Redis 读取标记失败，交由调用方回查数据库兜底：key={}, err={}", key, e.getMessage());
            return null;
        }
    }

    public String fullKey(String key) {
        return properties.getKeyPrefix() + key;
    }

    private String readJson(String key) {
        try {
            return redisTemplate.opsForValue().get(fullKey(key));
        } catch (DataAccessException e) {
            log.warn("Redis 读取失败，降级回源 MySQL：key={}, err={}", key, e.getMessage());
            return null;
        }
    }

    private Collection<String> fullKeys(String... keys) {
        if (keys == null || keys.length == 0) {
            return java.util.Collections.emptyList();
        }
        return Arrays.stream(keys).filter(k -> k != null && !k.isEmpty())
                .map(this::fullKey)
                .collect(Collectors.toList());
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}