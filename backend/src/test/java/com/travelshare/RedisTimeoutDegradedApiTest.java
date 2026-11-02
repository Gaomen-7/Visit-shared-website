package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * 票 04：连接超时降级。把 Redis 指向不可路由地址（TEST-NET-1）并给出短超时，
 * 用例不依赖 Redis 进程启停，任意环境可稳定复现。
 */
@TestPropertySource(properties = {
        "spring.redis.host=192.0.2.1",
        "spring.redis.connect-timeout=500ms",
        "spring.redis.timeout=500ms"
})
class RedisTimeoutDegradedApiTest extends IntegrationTestBase {

    @Test
    void readPathAndLoginDegradeOnConnectTimeout() throws Exception {
        assertThat(getWithToken("/api/home/article/hot", null).getStatusCodeValue()).isEqualTo(200);

        String token = registerAndLogin("redis_timeout_user", "123456");
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        // 账号治理动作同样降级成功：SMEMBERS 超时后直接跳过黑名单，不逐 token 挂起。
        assertThat(putJson("/api/admin/user/status",
                "{\"id\":" + userIdOf("redis_timeout_user") + ",\"status\":0}", adminToken())
                .getStatusCodeValue()).isEqualTo(200);
    }
}
