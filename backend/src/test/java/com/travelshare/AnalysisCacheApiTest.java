package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 07：六个分析接口的结果缓存（键 {@code stats:<接口名>:<时间范围>}，TTL 10 分钟）。
 *
 * <p>缓存生效的判据一律是外部可观察行为：TTL 内返回的数据不变、按接口 + 时间范围分别存放、
 * 看板接口不进缓存。不写「缓存命中时数据库查询次数为 0」这类实现细节断言。
 */
class AnalysisCacheApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<String> ENDPOINTS = List.of(
            "/api/admin/analysis/overview",
            "/api/admin/analysis/trend",
            "/api/admin/analysis/topArticles",
            "/api/admin/analysis/tagCloud",
            "/api/admin/analysis/destinationRank",
            "/api/admin/analysis/activeHour");

    @Test
    void allSixEndpointsStayUnchangedWithinTtlEvenAfterNewDataIsWritten() throws Exception {
        long author = registerUser("acache_within");
        LocalDate today = LocalDate.now();
        long first = insertVisible(author, "缓存内-首篇", 1L, today, 1, 0);
        associateTag(first, 1L);

        List<JsonNode> before = new ArrayList<>();
        for (String endpoint : ENDPOINTS) {
            before.add(data(endpoint, "?range=7d"));
        }

        // 写库：新增一篇更热的可见攻略（另一个目的地 + 新标签），六接口的原生结果理应全部变化。
        long second = insertVisible(author, "缓存内-新篇", 2L, today, 500, 500);
        associateTag(second, 2L);
        associateTag(second, 3L);

        for (int i = 0; i < ENDPOINTS.size(); i++) {
            JsonNode after = data(ENDPOINTS.get(i), "?range=7d");
            assertThat(after)
                    .as("TTL 内 %s 的响应不应被新写入的数据改变", ENDPOINTS.get(i))
                    .isEqualTo(before.get(i));
        }
    }

    @Test
    void rangeIsPartOfTheCacheKeySoWindowsNeverPolluteEachOther() throws Exception {
        long author = registerUser("acache_range");
        LocalDate today = LocalDate.now();
        insertVisible(author, "缓存范围-窗口内", 1L, today.minusDays(1), 0, 0);
        insertVisible(author, "缓存范围-窗口外", 1L, today.minusDays(10), 0, 0);

        JsonNode seven = data("/api/admin/analysis/trend", "?range=7d");
        JsonNode thirty = data("/api/admin/analysis/trend", "?range=30d");
        assertThat(total(seven.path("articleCounts"))).isEqualTo(1L);
        assertThat(total(thirty.path("articleCounts"))).isEqualTo(2L);

        // 30d 已进缓存后再读 7d：不能读到另一个窗口的结果。
        JsonNode sevenAgain = data("/api/admin/analysis/trend", "?range=7d");
        assertThat(sevenAgain.path("range").asText()).isEqualTo("7d");
        assertThat(sevenAgain.path("dates").size()).isEqualTo(7);
        assertThat(total(sevenAgain.path("articleCounts"))).isEqualTo(1L);
    }

    @Test
    void dashboardOverviewStaysRealtimeAndNeverEntersTheCache() throws Exception {
        long author = registerUser("acache_board");
        LocalDate today = LocalDate.now();
        insertVisible(author, "看板-首篇", 1L, today, 0, 0);

        // 先建立分析 overview 缓存，确认看板与分析缓存互不干扰。
        JsonNode analysisBefore = data("/api/admin/analysis/overview", "");
        long boardTotalBefore = dashboard().path("articleTotal").asLong();

        insertVisible(author, "看板-新篇", 1L, today, 0, 0);

        assertThat(dashboard().path("articleTotal").asLong())
                .as("看板不进缓存：写库后立即反映新数据（守住 FR-BOARD-01 两时点一致）")
                .isEqualTo(boardTotalBefore + 1L);

        // 同一时刻分析 overview 仍在 TTL 内，维持原快照。
        assertThat(data("/api/admin/analysis/overview", ""))
                .as("分析缓存不应把看板一起冻住")
                .isEqualTo(analysisBefore);
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode data(String path, String query) throws Exception {
        ResponseEntity<String> response = getWithToken(path + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private JsonNode dashboard() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/admin/stats/overview", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private long insertVisible(long author, String title, long destinationId, LocalDate day,
                               int likeCount, int collectCount) {
        return insertArticle(author, destinationId, title, "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, likeCount, collectCount, 0,
                day.atTime(10, 0).format(STAMP));
    }

    private long total(JsonNode numbers) {
        long total = 0;
        for (JsonNode number : numbers) {
            total += number.asLong();
        }
        return total;
    }
}
