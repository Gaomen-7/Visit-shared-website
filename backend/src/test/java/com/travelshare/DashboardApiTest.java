package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 09：数据看板 overview 聚合（AD4）。
 *
 * <p>一致性断言全部以 JdbcTemplate 直查库内真实状态为基准：四项指标、五态分布、TOP10 排序逐一相等；
 * 不写计时断言（本地数据量下无判别力，时效性留给验收实测）。
 */
class DashboardApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // --------------------------------------------------------------- 四项指标

    @Test
    void overviewCountersEqualDirectDatabaseAggregates() throws Exception {
        long alpha = registerUser("dash_alpha");
        long beta = registerUser("dash_beta");
        // 禁用者仍计入用户总数（账号治理与内容治理分离）。
        jdbc.update("UPDATE user SET status = 0 WHERE id = ?", beta);

        // 当日零点后 1 小时：无论当前时刻都落在「今日」，避免午夜前后用 now() 造成跨日闪断。
        String today = LocalDate.now().atStartOfDay().plusHours(1).format(STAMP);
        String old = LocalDate.now().minusDays(3).atTime(9, 0).format(STAMP);

        insertArticle(alpha, 1L, "dash_draft", "正文", "正文", null, 3, 1000,
                DRAFT, null, 0, 0, 0, 0, 0, today);
        insertArticle(alpha, 1L, "dash_pending", "正文", "正文", null, 3, 1000,
                PENDING, null, 0, 0, 0, 0, 0, today);
        insertArticle(alpha, 1L, "dash_approved", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 0, 0, 0, 0, today);
        insertArticle(alpha, 1L, "dash_rejected", "正文", "正文", null, 3, 1000,
                REJECTED, "不合规", 0, 0, 0, 0, 0, today);
        insertArticle(alpha, 1L, "dash_off", "正文", "正文", null, 3, 1000,
                OFF, "已下架", 0, 0, 0, 0, 0, today);
        // 逻辑删的攻略不计入总数与今日新增，也不进五态分布。
        insertArticle(alpha, 1L, "dash_deleted", "正文", "正文", null, 3, 1000,
                APPROVED, null, 1, 0, 0, 0, 0, today);
        // 旧攻略计入总数但不计入今日新增。
        insertArticle(alpha, 1L, "dash_old", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 0, 0, 0, 0, old);

        JsonNode data = overview();

        assertThat(data.path("userTotal").asLong()).isEqualTo(
                jdbc.queryForObject("SELECT COUNT(*) FROM user WHERE deleted = 0", Long.class));
        assertThat(data.path("articleTotal").asLong()).isEqualTo(
                jdbc.queryForObject("SELECT COUNT(*) FROM article WHERE deleted = 0", Long.class));
        assertThat(data.path("todayNewUsers").asLong()).isEqualTo(
                jdbc.queryForObject("SELECT COUNT(*) FROM user WHERE deleted = 0"
                        + " AND create_time >= ?", Long.class, todayStart()));
        assertThat(data.path("todayNewArticles").asLong()).isEqualTo(
                jdbc.queryForObject("SELECT COUNT(*) FROM article WHERE deleted = 0"
                        + " AND create_time >= ?", Long.class, todayStart()));

        // 口径要点：今日只算当日零点后的 create_time，旧攻略不进今日新增。
        assertThat(data.path("todayNewArticles").asLong()).isEqualTo(5);
        // 用户总数含 ADMIN 种子与被禁用者。
        assertThat(data.path("userTotal").asLong()).isEqualTo(3);

        JsonNode distribution = data.path("statusDistribution");
        assertStatusCountEquals(distribution, "draft", DRAFT);
        assertStatusCountEquals(distribution, "pending", PENDING);
        assertStatusCountEquals(distribution, "approved", APPROVED);
        assertStatusCountEquals(distribution, "rejected", REJECTED);
        assertStatusCountEquals(distribution, "off", OFF);

        // 不变量：五态分布之和恒等于攻略总数（未删除全状态，五态都计）。
        long sum = distribution.path("draft").asLong()
                + distribution.path("pending").asLong()
                + distribution.path("approved").asLong()
                + distribution.path("rejected").asLong()
                + distribution.path("off").asLong();
        assertThat(sum).isEqualTo(data.path("articleTotal").asLong());
    }

    // ----------------------------------------------------------------- TOP10

    @Test
    void topTenMatchesHotFormulaAndExcludesNonVisibleArticles() throws Exception {
        long author = registerUser("dash_hot");
        String today = LocalDate.now().atStartOfDay().plusHours(1).format(STAMP);

        // 12 条前台可见攻略：热度（like + collect）从 12 递减，浏览量递增，验证最热公式名次。
        for (int i = 1; i <= 12; i++) {
            insertArticle(author, 1L, "hot_visible_" + i, "正文", "正文", null, 3, 1000,
                    APPROVED, null, 0, i, 13 - i, 0, 0, today);
        }
        // 同热度时按 view_count DESC、再按 id DESC 破缺。
        insertArticle(author, 1L, "hot_tie_high_view", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 200, 7, 7, 0, today);
        insertArticle(author, 1L, "hot_tie_low_view", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 1, 7, 7, 0, today);

        // 非前台可见攻略即便热度极高也不得出现在 TOP10。
        long pending = insertArticle(author, 1L, "hot_pending", "正文", "正文", null, 3, 1000,
                PENDING, null, 0, 0, 999, 999, 0, today);
        long rejected = insertArticle(author, 1L, "hot_rejected", "正文", "正文", null, 3, 1000,
                REJECTED, "不合规", 0, 0, 999, 999, 0, today);
        long off = insertArticle(author, 1L, "hot_off", "正文", "正文", null, 3, 1000,
                OFF, "已下架", 0, 0, 999, 999, 0, today);
        long deleted = insertArticle(author, 1L, "hot_deleted", "正文", "正文", null, 3, 1000,
                APPROVED, null, 1, 0, 999, 999, 0, today);

        JsonNode data = overview();
        JsonNode top = data.path("topArticles");
        assertThat(top.size()).isEqualTo(10);

        List<Long> expectedIds = jdbc.queryForList(
                "SELECT id FROM article WHERE status = 2 AND deleted = 0"
                        + " ORDER BY (like_count + collect_count) DESC, view_count DESC, id DESC"
                        + " LIMIT 10",
                Long.class);
        List<Long> actualIds = new ArrayList<>();
        top.forEach(node -> actualIds.add(node.path("id").asLong()));
        assertThat(actualIds).isEqualTo(expectedIds);

        assertThat(actualIds).doesNotContain(pending, rejected, off, deleted);
        top.forEach(node -> {
            long id = node.path("id").asLong();
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT title, like_count, collect_count FROM article WHERE id = ?", id);
            assertThat(node.path("title").asText()).isEqualTo(row.get("title"));
            assertThat(node.path("likeCount").asInt())
                    .isEqualTo(((Number) row.get("like_count")).intValue());
            assertThat(node.path("collectCount").asInt())
                    .isEqualTo(((Number) row.get("collect_count")).intValue());
            assertThat(node.path("heatScore").asInt())
                    .isEqualTo(node.path("likeCount").asInt() + node.path("collectCount").asInt());
        });
    }

    // ------------------------------------------------------------- 只读与鉴权

    @Test
    void overviewIsReadOnlyAndDoesNotTouchViewCounts() throws Exception {
        long author = registerUser("dash_readonly");
        long articleId = insertApproved(author, "只读攻略", "2026-10-01 09:00:00");
        jdbc.update("UPDATE article SET view_count = 7 WHERE id = ?", articleId);

        overview();
        overview();

        // 纯只读聚合：不产生写动作，也不像前台详情读路径那样累加浏览量。
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?",
                Integer.class, articleId)).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(1);
    }

    @Test
    void overviewIsAdminOnly() throws Exception {
        ResponseEntity<String> anonymous = getWithToken("/api/admin/stats/overview", null);
        assertErrorEnvelope(anonymous, 401);

        String userToken = registerAndLogin("dash_reader", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/stats/overview", userToken), 403);

        assertThat(getWithToken("/api/admin/stats/overview", adminToken()).getStatusCodeValue())
                .isEqualTo(200);
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode overview() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/admin/stats/overview", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private void assertStatusCountEquals(JsonNode distribution, String field, int status) {
        long expected = jdbc.queryForObject("SELECT COUNT(*) FROM article WHERE deleted = 0 AND status = ?",
                Long.class, status);
        assertThat(distribution.path(field).asLong()).isEqualTo(expected);
    }

    private String todayStart() {
        return LocalDate.now().atStartOfDay().format(STAMP);
    }
}
