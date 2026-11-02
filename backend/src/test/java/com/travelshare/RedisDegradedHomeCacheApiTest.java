package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * 票 03：Redis 不可用（连接失败）时首页热门接口仍 200，且数据与直查一致。
 */
@TestPropertySource(properties = "spring.redis.port=1")
class RedisDegradedHomeCacheApiTest extends HomeCacheTestSupport {

    @Test
    void hotArticlesStillServeFromDatabaseWhenRedisIsUnreachable() throws Exception {
        long author = registerUser("hot_cache_degraded");
        for (int i = 1; i <= 8; i++) {
            insertVisibleWithHeat(author, "降级-" + i, i, 0);
        }

        assertThat(hotIds()).containsExactlyElementsOf(directHotIdsFromDb());
        assertThat(getHome("/api/home/carousel").size()).isZero();
        assertThat(getHome("/api/home/article/latest").size()).isEqualTo(8);
        assertThat(getHome("/api/home/destination/hot").size()).isEqualTo(6);
    }
}
