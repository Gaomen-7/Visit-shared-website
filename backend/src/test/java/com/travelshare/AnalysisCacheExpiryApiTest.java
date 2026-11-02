package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 07：TTL 过后缓存自动更新。用可配置的短 TTL（1 秒）观察过期，不实等 10 分钟。
 */
@TestPropertySource(properties = "app.cache.stats-ttl-seconds=1")
class AnalysisCacheExpiryApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Test
    void refreshedDataAppearsAfterTtlExpires() throws Exception {
        long author = registerUser("acache_expiry");
        LocalDate today = LocalDate.now();
        insertVisible(author, "过期前-昨日", today.minusDays(1), 1L);

        JsonNode before = trend("?range=7d");
        assertThat(todayCount(before, today)).isZero();

        insertVisible(author, "过期后-今日", today, 2L);
        Thread.sleep(1500);

        JsonNode after = trend("?range=7d");
        assertThat(todayCount(after, today))
                .as("TTL 过期后再请求，返回值应包含新写入的数据")
                .isEqualTo(1L);
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode trend(String query) throws Exception {
        ResponseEntity<String> response =
                getWithToken("/api/admin/analysis/trend" + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private long todayCount(JsonNode data, LocalDate today) {
        JsonNode dates = data.path("dates");
        JsonNode counts = data.path("articleCounts");
        for (int i = 0; i < dates.size(); i++) {
            if (dates.get(i).asText().equals(today.toString())) {
                return counts.get(i).asLong();
            }
        }
        throw new AssertionError("趋势分桶里找不到今天：" + today);
    }

    private long insertVisible(long author, String title, LocalDate day, long destinationId) {
        return insertArticle(author, destinationId, title, "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0,
                day.atTime(10, 0).format(STAMP));
    }
}
