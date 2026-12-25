package com.travelshare.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 热点缓存配置（P1-3）：统一 key 前缀按环境隔离（开发 travelshare: / 测试 travelshare:test:），
 * TTL 默认 5 分钟（300 秒），可按需通过 {@code app.cache.ttl-seconds} 调整。
 */
@Component
@ConfigurationProperties(prefix = "app.cache")
public class CacheProperties {

    /** 统一 key 前缀，隔离不同环境 / 开发库与测试库。 */
    private String keyPrefix = "travelshare:";

    /** 热点缓存默认过期时间（秒），默认 5 分钟。 */
    private long ttlSeconds = 300;

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }

    public void setTtlSeconds(long ttlSeconds) {
        this.ttlSeconds = ttlSeconds;
    }
}