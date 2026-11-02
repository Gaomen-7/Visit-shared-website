package com.travelshare.common;

import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * Token 登记与黑名单（GDD §7.3，FR-CACHE-01）。
 *
 * <p>登录签发时登记 token；禁用 / 重置密码 / 改密发生时把该用户仍有效的 token 逐个写入黑名单，
 * TTL 取该 token 的剩余有效期，因此 token 自然过期后黑名单条目同步过期，Redis 不留死键。
 * 一切 Redis 操作经 {@link RedisCache} 降级：Redis 不可用时登记与黑名单都静默跳过，
 * token 回到「至多 2h 自然过期」的 P0 口径。
 */
@Component
public class TokenRegistry {

    private static final String BLACKLIST_VALUE = "1";

    private final RedisCache redisCache;
    private final JwtUtil jwtUtil;

    public TokenRegistry(RedisCache redisCache, JwtUtil jwtUtil) {
        this.redisCache = redisCache;
        this.jwtUtil = jwtUtil;
    }

    /** 登录登记：TTL 取该 token 的剩余有效期（2h），与 JWT 自身有效期同步。 */
    public void register(String token, Long userId) {
        if (token == null || token.isEmpty()) {
            return;
        }
        long ttlSeconds = jwtUtil.remainingValiditySeconds(token);
        if (ttlSeconds <= 0) {
            return;
        }
        String tokenId = TokenDigest.sha256Hex(token);
        redisCache.set(RedisKeys.authToken(tokenId), String.valueOf(userId), ttlSeconds);
        redisCache.addToSet(RedisKeys.authTokens(userId), tokenId);
    }

    /** 黑名单命中即视为未登录；Redis 降级时读到 null，等同于未命中（回到自然过期口径）。 */
    public boolean isBlacklisted(String token) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        return redisCache.get(RedisKeys.blacklist(TokenDigest.sha256Hex(token))) != null;
    }

    /**
     * 把该用户全部在途 token 写入黑名单。读取索引时惰性剔除已自然过期的标识，
     * 索引本身不设 TTL（Redis Set 不支持成员级 TTL）。
     */
    public void invalidateAll(Long userId) {
        if (userId == null) {
            return;
        }
        Set<String> tokenIds = redisCache.setMembers(RedisKeys.authTokens(userId));
        for (String tokenId : tokenIds) {
            long remaining = redisCache.ttlSeconds(RedisKeys.authToken(tokenId));
            if (remaining > 0) {
                redisCache.set(RedisKeys.blacklist(tokenId), BLACKLIST_VALUE, remaining);
            } else {
                redisCache.removeFromSet(RedisKeys.authTokens(userId), tokenId);
            }
        }
    }
}
