package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.travelshare.common.RedisKeys;
import com.travelshare.common.TokenDigest;

/**
 * 票 01：Redis 底座进场 —— 登录登记键与 TTL 按 GDD §7.3 口径，鉴权行为零改变。
 *
 * <p>本用例需要断言 Redis 内的登记状态（票面明确要求「键与 TTL 按 GDD §7.3 口径」），
 * 其余一切判据仍从 HTTP 响应观察。
 */
class RedisTokenRegistrationApiTest extends IntegrationTestBase {

    @Test
    void loginRegistersTokenWithUserIndexAndTwoHourTtl() throws Exception {
        String token = registerAndLogin("redis_reg", "123456");
        long userId = userIdOf("redis_reg");
        String tokenId = TokenDigest.sha256Hex(token);

        assertThat(redisTemplate.opsForValue().get(RedisKeys.authToken(tokenId)))
                .isEqualTo(String.valueOf(userId));
        Long ttl = redisTemplate.getExpire(RedisKeys.authToken(tokenId), TimeUnit.SECONDS);
        assertThat(ttl).isBetween(7190L, 7200L);
        assertThat(redisTemplate.opsForSet().members(RedisKeys.authTokens(userId)))
                .containsExactly(tokenId);
    }

    @Test
    void registrationDoesNotChangeAnyAcceptedAuthBehavior() throws Exception {
        String token = registerAndLogin("redis_auth_same", "123456");

        // 登录档：有效 token 仍 200；ADMIN 档：非 ADMIN 仍 403。
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken("/api/admin/user/page", token).getStatusCodeValue()).isEqualTo(403);

        // 无 token 与无效 token 仍是 401（登记不制造放行）。
        assertErrorEnvelope(getWithToken("/api/user/profile", null), 401);
        assertErrorEnvelope(getWithToken("/api/user/profile", token + "x"), 401);
    }

    @Test
    void repeatedLoginKeepsBothTokensInUserIndex() throws Exception {
        registerAndLogin("redis_index", "123456");
        long userId = userIdOf("redis_index");
        // JWT 的 iat/exp 以秒为单位，跨秒登录才保证两个 token 字符串不同（多设备语义）。
        Thread.sleep(1200);
        String second = login("redis_index", "123456");

        assertThat(redisTemplate.opsForSet().members(RedisKeys.authTokens(userId)))
                .hasSize(2)
                .contains(TokenDigest.sha256Hex(second));
    }
}
