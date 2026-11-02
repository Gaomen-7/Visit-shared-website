package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * 票 03：TTL 过后缓存自动更新。用可配置的短 TTL（1 秒）避免用例等待 5 分钟。
 */
@TestPropertySource(properties = "app.cache.home-hot-ttl-seconds=1")
class HomeHotCacheExpiryApiTest extends HomeCacheTestSupport {

    @Test
    void refreshesAfterTtlExpires() throws Exception {
        long author = registerUser("hot_cache_expiry");
        for (int i = 1; i <= 8; i++) {
            insertVisibleWithHeat(author, "过期前-" + i, i, 0);
        }
        List<Long> before = hotIds();
        assertThat(before).hasSize(8);

        long hotter = insertVisibleWithHeat(author, "过期后-更热", 500, 500);
        Thread.sleep(1500);

        List<Long> after = hotIds();
        assertThat(after.get(0)).isEqualTo(hotter);
        assertThat(after).isNotEqualTo(before);
    }
}
