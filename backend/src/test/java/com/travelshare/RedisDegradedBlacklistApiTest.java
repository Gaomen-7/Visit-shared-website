package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

/**
 * 票 02：Redis 不可用时，禁用 / 重置密码 / 改密三动作照常成功，登录照常可用
 * （黑名单校验跳过，token 回到「至多 2h 自然过期」的 P0 口径）。
 */
@TestPropertySource(properties = "spring.redis.port=1")
class RedisDegradedBlacklistApiTest extends IntegrationTestBase {

    @Test
    void governanceActionsStillSucceedAndLoginStillWorks() throws Exception {
        String token = registerAndLogin("bl_degraded", "123456");
        long userId = userIdOf("bl_degraded");

        assertThat(putJson("/api/admin/user/status",
                "{\"id\":" + userId + ",\"status\":0}", adminToken()).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(putJson("/api/admin/user/password/reset",
                "{\"id\":" + userId + "}", adminToken()).getStatusCodeValue())
                .isEqualTo(200);

        // 降级下没有黑名单：token 至多 2h 自然过期（P0 口径），治理动作本身不报错。
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        ResponseEntity<String> reEnable = putJson("/api/admin/user/status",
                "{\"id\":" + userId + ",\"status\":1}", adminToken());
        assertThat(reEnable.getStatusCodeValue()).isEqualTo(200);

        assertThat(postJson("/api/auth/login",
                "{\"username\":\"bl_degraded\",\"password\":\"123456\"}", null)
                .getStatusCodeValue()).isEqualTo(200);
    }

    @Test
    void selfPasswordChangeStillSucceeds() throws Exception {
        String token = registerAndLogin("bl_degraded_pwd", "123456");

        assertThat(putJson("/api/user/password",
                "{\"oldPassword\":\"123456\",\"newPassword\":\"newpass7\"}", token)
                .getStatusCodeValue()).isEqualTo(200);
    }
}
