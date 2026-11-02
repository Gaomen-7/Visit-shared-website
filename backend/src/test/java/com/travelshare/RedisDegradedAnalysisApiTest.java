package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 07：Redis 不可用（客户端连向不可达地址）时六个分析接口仍 200，
 * 数值与 JdbcTemplate 直查一致——降级走回源直查库，缓存组件故障不阻塞分析页。
 */
@TestPropertySource(properties = "spring.redis.port=1")
class RedisDegradedAnalysisApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<String> ENDPOINTS = List.of(
            "/api/admin/analysis/overview",
            "/api/admin/analysis/trend",
            "/api/admin/analysis/topArticles",
            "/api/admin/analysis/tagCloud",
            "/api/admin/analysis/destinationRank",
            "/api/admin/analysis/activeHour");

    @Test
    void allSixEndpointsStillServeCorrectValuesFromDatabase() throws Exception {
        long author = registerUser("acache_degraded");
        LocalDate today = LocalDate.now();
        long newest = insertVisible(author, "降级-今日热", today, 1L, 10, 5);
        long older = insertVisible(author, "降级-昨日", today.minusDays(1), 2L, 3, 2);
        associateTag(newest, 1L);
        associateTag(older, 2L);

        List<JsonNode> responses = new ArrayList<>();
        for (String endpoint : ENDPOINTS) {
            responses.add(data(endpoint, "?range=30d"));
        }

        long dbArticleTotal = jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE deleted = 0", Long.class);

        // 总览：攻略总数与五态分布的五项之和都等于直查值。
        JsonNode overview = responses.get(0);
        assertThat(overview.path("articleTotal").asLong()).isEqualTo(dbArticleTotal);
        JsonNode distribution = overview.path("statusDistribution");
        long distributionSum = 0;
        for (String status : List.of("draft", "pending", "approved", "rejected", "off")) {
            distributionSum += distribution.path(status).asLong();
        }
        assertThat(distributionSum).isEqualTo(dbArticleTotal);

        // 趋势：今天与昨天的分桶 == JDBC 按天计数。
        JsonNode trend = responses.get(1);
        assertThat(trendCount(trend, today))
                .isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM article"
                        + " WHERE deleted = 0 AND DATE(create_time) = ?", Long.class, today.toString()));
        assertThat(trendCount(trend, today.minusDays(1)))
                .isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM article"
                        + " WHERE deleted = 0 AND DATE(create_time) = ?", Long.class,
                        today.minusDays(1).toString()));

        // 热门攻略：id 序列 == JDBC 按最热公式排出的序列（含并列破缺）。
        LocalDateTime start = today.minusDays(29).atStartOfDay();
        LocalDateTime endExclusive = today.plusDays(1).atStartOfDay();
        List<Long> expectedTopIds = jdbc.queryForList(
                "SELECT id FROM article WHERE status = 2 AND deleted = 0"
                        + " AND create_time >= ? AND create_time < ?"
                        + " ORDER BY (like_count + collect_count) DESC, view_count DESC, id DESC"
                        + " LIMIT 10", Long.class, start.format(STAMP), endExclusive.format(STAMP));
        assertThat(ids(responses.get(2).path("articles"), "id"))
                .containsExactlyElementsOf(expectedTopIds);

        // 标签词云：首项与 JDBC 分组计数一致（并列按 tag_id ASC）。
        Map<String, Object> expectedTopTag = jdbc.queryForMap(
                "SELECT t.name AS name, COUNT(*) AS `value` FROM article_tag atg"
                        + " INNER JOIN tag t ON t.id = atg.tag_id AND t.deleted = 0"
                        + " INNER JOIN article a ON a.id = atg.article_id"
                        + " WHERE a.status = 2 AND a.deleted = 0"
                        + " GROUP BY atg.tag_id, t.name ORDER BY `value` DESC, atg.tag_id ASC LIMIT 1");
        JsonNode topTag = responses.get(3).path("tags").get(0);
        assertThat(topTag.path("name").asText()).isEqualTo(expectedTopTag.get("name"));
        assertThat(topTag.path("value").asLong())
                .isEqualTo(((Number) expectedTopTag.get("value")).longValue());

        // 目的地热度：首名与 JDBC 分组计数一致（并列按 destination_id ASC）。
        Map<String, Object> expectedTopDestination = jdbc.queryForMap(
                "SELECT a.destination_id AS destinationId, COUNT(*) AS `count` FROM article a"
                        + " WHERE a.status = 2 AND a.deleted = 0 AND a.destination_id IS NOT NULL"
                        + " GROUP BY a.destination_id ORDER BY `count` DESC, a.destination_id ASC LIMIT 1");
        JsonNode topDestination = responses.get(4).path("destinations").get(0);
        assertThat(topDestination.path("destinationId").asLong())
                .isEqualTo(((Number) expectedTopDestination.get("destinationId")).longValue());
        assertThat(topDestination.path("count").asLong())
                .isEqualTo(((Number) expectedTopDestination.get("count")).longValue());

        // 发布时段热力：168 格计数之和 == JDBC 直查的前台可见攻略数。
        long cellSum = 0;
        for (JsonNode cell : responses.get(5).path("cells")) {
            cellSum += cell.path("count").asLong();
        }
        assertThat(cellSum).isEqualTo(jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE status = 2 AND deleted = 0"
                        + " AND create_time >= ? AND create_time < ?",
                Long.class, start.format(STAMP), endExclusive.format(STAMP)));
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode data(String path, String query) throws Exception {
        ResponseEntity<String> response = getWithToken(path + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private long trendCount(JsonNode trend, LocalDate day) {
        JsonNode dates = trend.path("dates");
        JsonNode counts = trend.path("articleCounts");
        for (int i = 0; i < dates.size(); i++) {
            if (dates.get(i).asText().equals(day.toString())) {
                return counts.get(i).asLong();
            }
        }
        throw new AssertionError("趋势分桶里找不到 " + day);
    }

    private List<Long> ids(JsonNode array, String field) {
        List<Long> result = new ArrayList<>();
        array.forEach(node -> result.add(node.path(field).asLong()));
        return result;
    }

    private long insertVisible(long author, String title, LocalDate day, long destinationId,
                               int likeCount, int collectCount) {
        return insertArticle(author, destinationId, title, "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, likeCount, collectCount, 0,
                day.atTime(10, 0).format(STAMP));
    }
}
