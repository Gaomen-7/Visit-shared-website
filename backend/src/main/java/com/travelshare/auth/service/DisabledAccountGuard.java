package com.travelshare.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.travelshare.account.entity.User;
import com.travelshare.account.mapper.UserMapper;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.common.JwtProperties;

/**
 * 账号禁用标记（P1-3）：管理员禁用账号后旧 JWT 即时失效踢下线。
 *
 * <p>采用用户维度标记 {@code auth:disabled:{userId} = "1"}，天然覆盖该用户所有多端已签发的未过期 JWT：
 * <ul>
 *   <li>禁用成功落库后写入标记，TTL = JWT 有效期 + 60s 缓冲（≥ JWT 有效期，签名 token 最长寿命内都命中）；</li>
 *   <li>重新启用成功落库后删除标记，账号恢复访问；</li>
 *   <li>校验优先读 Redis；Redis 异常时回查一次 user 表 {@code status != 1} 兜底。</li>
 * </ul>
 */
@Component
public class DisabledAccountGuard {

    private static final Logger log = LoggerFactory.getLogger(DisabledAccountGuard.class);
    private static final long TTL_BUFFER_SECONDS = 60;

    private final CacheService cacheService;
    private final UserMapper userMapper;
    private final JwtProperties jwtProperties;

    public DisabledAccountGuard(CacheService cacheService, UserMapper userMapper, JwtProperties jwtProperties) {
        this.cacheService = cacheService;
        this.userMapper = userMapper;
        this.jwtProperties = jwtProperties;
    }

    /** 是否处于禁用态：命中 Redis 标记即禁用；Redis 异常时回查数据库 status 兜底。 */
    public boolean isDisabled(Long userId) {
        if (userId == null) {
            return false;
        }
        Boolean flagged = cacheService.hasFlag(CacheKeys.authDisabled(userId));
        if (Boolean.TRUE.equals(flagged)) {
            return true;
        }
        if (Boolean.FALSE.equals(flagged)) {
            return false;
        }
        return isDisabledInDb(userId);
    }

    /** 禁用标记 TTL（秒）：JWT 有效期 + 60s 缓冲，保证不短于任何在途 token 的剩余寿命。 */
    public long disabledFlagTtlSeconds() {
        return jwtProperties.getExpireHours() * 3600 + TTL_BUFFER_SECONDS;
    }

    /** 事务提交后写入禁用标记（TTL ≥ JWT 有效期）。 */
    public void markDisabledAfterCommit(Long userId) {
        cacheService.setFlagAfterCommit(CacheKeys.authDisabled(userId), "1", disabledFlagTtlSeconds());
    }

    /** 事务提交后清除禁用标记。 */
    public void clearDisabledAfterCommit(Long userId) {
        cacheService.evictAfterCommit(CacheKeys.authDisabled(userId));
    }

    private boolean isDisabledInDb(Long userId) {
        try {
            User user = userMapper.selectById(userId);
            return user == null || user.getStatus() == null || user.getStatus() != 1;
        } catch (RuntimeException e) {
            log.warn("Redis 降级后回查 user 表失败，按未禁用放行：userId={}, err={}", userId, e.getMessage());
            return false;
        }
    }
}