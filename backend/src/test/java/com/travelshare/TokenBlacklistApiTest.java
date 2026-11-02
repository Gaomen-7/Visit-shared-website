package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import com.travelshare.common.JwtUtil;
import com.travelshare.common.RedisKeys;
import com.travelshare.common.TokenDigest;
import com.travelshare.common.TokenRegistry;

/**
 * 票 02：Token 黑名单（FR-CACHE-01 最后防线）。
 *
 * <p>判据一律从真实 HTTP 请求观察：禁用 / 重置密码 / 改密后旧 token 下一次请求就是 401，
 * 统一信封 {code:401, message, data:null}。仅两处需要直接观测 Redis（票面明确要求）：
 * 黑名单 TTL 与剩余有效期一致、token 过期后不留死键。
 */
class TokenBlacklistApiTest extends IntegrationTestBase {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private TokenRegistry tokenRegistry;

    // ------------------------------------------------------- 三个动作立即失效

    @Test
    void disableInvalidatesTokenOnNextRequest() throws Exception {
        String token = registerAndLogin("bl_disable", "123456");
        long userId = userIdOf("bl_disable");
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        assertThat(adminPut("/api/admin/user/status", statusJson(userId, 0)).getStatusCodeValue())
                .isEqualTo(200);

        assertErrorEnvelope(getWithToken("/api/user/profile", token), 401);
    }

    @Test
    void resetPasswordInvalidatesTokenOnNextRequest() throws Exception {
        String token = registerAndLogin("bl_reset", "123456");
        long userId = userIdOf("bl_reset");
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        assertThat(adminPut("/api/admin/user/password/reset", "{\"id\":" + userId + "}")
                .getStatusCodeValue()).isEqualTo(200);

        assertErrorEnvelope(getWithToken("/api/user/profile", token), 401);
    }

    @Test
    void changePasswordInvalidatesTokenOnNextRequest() throws Exception {
        String token = registerAndLogin("bl_change", "123456");
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        assertThat(putJson("/api/user/password",
                "{\"oldPassword\":\"123456\",\"newPassword\":\"newpass8\"}", token)
                .getStatusCodeValue()).isEqualTo(200);

        assertErrorEnvelope(getWithToken("/api/user/profile", token), 401);
    }

    // --------------------------------------------------------------- 覆盖范围

    @Test
    void disablingOneUserInvalidatesAllTheirDevicesButNotOtherUsers() throws Exception {
        String first = registerAndLogin("bl_multi_disable", "123456");
        long disabledId = userIdOf("bl_multi_disable");
        // JWT 的 iat/exp 以秒为单位，跨秒登录才保证两个 token 字符串不同。
        Thread.sleep(1200);
        String second = login("bl_multi_disable", "123456");
        assertThat(first).isNotEqualTo(second);

        String otherToken = registerAndLogin("bl_multi_other", "123456");

        assertThat(adminPut("/api/admin/user/status", statusJson(disabledId, 0)).getStatusCodeValue())
                .isEqualTo(200);

        assertErrorEnvelope(getWithToken("/api/user/profile", first), 401);
        assertErrorEnvelope(getWithToken("/api/user/profile", second), 401);
        assertThat(getWithToken("/api/user/profile", otherToken).getStatusCodeValue()).isEqualTo(200);
    }

    /**
     * 存量 token 口径不变：P0 签发的 token 没有登记，黑名单机制无法覆盖，
     * 仍按「至多 2h 自然过期」——不会被误作废。
     */
    @Test
    void unregisteredLegacyTokenKeepsNaturalExpiryOnDisable() throws Exception {
        registerAndLogin("bl_legacy", "123456");
        long userId = userIdOf("bl_legacy");
        // 显式 1h 存活，避免与刚签发的 2h token 在同一秒内生成相同字符串。
        String unregistered = jwtUtil.generateToken(userId, "USER", 3_600_000L);

        assertThat(adminPut("/api/admin/user/status", statusJson(userId, 0)).getStatusCodeValue())
                .isEqualTo(200);

        assertThat(getWithToken("/api/user/profile", unregistered).getStatusCodeValue()).isEqualTo(200);
    }

    /** 启用（恢复）不做黑名单撤销：被禁用作废的 token 不复活，重新登录即可。 */
    @Test
    void enablingAccountDoesNotReviveBlacklistedToken() throws Exception {
        String token = registerAndLogin("bl_enable", "123456");
        long userId = userIdOf("bl_enable");

        adminPut("/api/admin/user/status", statusJson(userId, 0));
        assertErrorEnvelope(getWithToken("/api/user/profile", token), 401);

        assertThat(adminPut("/api/admin/user/status", statusJson(userId, 1)).getStatusCodeValue())
                .isEqualTo(200);
        assertErrorEnvelope(getWithToken("/api/user/profile", token), 401);
        assertThat(login("bl_enable", "123456")).isNotBlank();
    }

    // ------------------------------------------------------------- TTL 与死键

    @Test
    void blacklistTtlMatchesTokenRemainingValidity() throws Exception {
        String token = registerAndLogin("bl_ttl", "123456");
        long userId = userIdOf("bl_ttl");
        Thread.sleep(2000);

        assertThat(adminPut("/api/admin/user/status", statusJson(userId, 0)).getStatusCodeValue())
                .isEqualTo(200);

        String tokenId = TokenDigest.sha256Hex(token);
        Long ttl = redisTemplate.getExpire(RedisKeys.blacklist(tokenId), TimeUnit.SECONDS);
        // 必须是「2h − 已过秒数」，而不是完整 7200：上界排除「误用完整有效期」的实现。
        assertThat(ttl).isBetween(7195L, 7199L);
    }

    @Test
    void expiredTokenLeavesNoDeadKeyAfterBlacklisting() throws Exception {
        registerAndLogin("bl_expire", "123456");
        long userId = userIdOf("bl_expire");
        String shortLived = jwtUtil.generateToken(userId, "USER", 2000L);
        tokenRegistry.register(shortLived, userId);

        assertThat(adminPut("/api/admin/user/status", statusJson(userId, 0)).getStatusCodeValue())
                .isEqualTo(200);

        String tokenId = TokenDigest.sha256Hex(shortLived);
        assertThat(redisTemplate.hasKey(RedisKeys.blacklist(tokenId))).isTrue();

        Thread.sleep(3500);
        assertThat(redisTemplate.hasKey(RedisKeys.blacklist(tokenId))).isFalse();
        assertThat(redisTemplate.hasKey(RedisKeys.authToken(tokenId))).isFalse();
    }

    // ------------------------------------------------------------------- 工具

    private String statusJson(long id, int status) {
        return "{\"id\":" + id + ",\"status\":" + status + "}";
    }

    private ResponseEntity<String> adminPut(String path, String json) throws Exception {
        return putJson(path, json, adminToken());
    }
}
