package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * 票 01：Redis 不可用（连接失败）时的登录降级。
 *
 * <p>把端口指向 1 触发连接失败，用例不依赖 Redis 进程启停，任意环境可稳定复现。
 * 应用启动同样走这条路径（Lettuce 惰性连接：启动阶段不连 Redis）。
 */
@TestPropertySource(properties = "spring.redis.port=1")
class RedisDegradedAuthApiTest extends IntegrationTestBase {

    @Test
    void loginAndAuthenticatedReadStillWorkWhenRedisIsUnreachable() throws Exception {
        String token = registerAndLogin("redis_down_user", "123456");

        assertThat(token).isNotBlank();
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken("/api/home/article/hot", null).getStatusCodeValue()).isEqualTo(200);
    }
}
