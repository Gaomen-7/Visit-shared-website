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
 * 票 03：分析页内容维度收齐——五态占比与热门 TOP10（FR-STATS-01）。
 *
 * <p>口径复用看板取数：攻略总数 = 未删除全状态、五态占比按 status 分组、TOP10 仅前台可见 + 最热公式。
 * 断言基准一律是 JdbcTemplate 直查库，且以「同一时点分析页攻略总数 == 看板攻略总数」作为口径一致判据。
 */
class AnalysisContentApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ------------------------------------------------- 总览：总数、五态与看板一致

    @Test
    void overviewContentMatchesBoardAndDatabase() throws Exception {
        long author = registerUser("content_overview");
        String today = LocalDate.now().atStartOfDay().plusHours(1).format(STAMP);
        // 覆盖五态 + 已删 + 窗口外旧数据：总数与五态都是未删除全状态口径，不随时间范围变化。
        insert(author, "content_old", APPROVED, 0, LocalDate.now().minusDays(45));
        insert(author, "content_draft", DRAFT, 0, LocalDate.now().minusDays(1));
        insert(author, "content_pending", PENDING, 0, LocalDate.now().minusDays(1));
        insert(author, "content_approved", APPROVED, 0, LocalDate.now().minusDays(1));
        insert(author, "content_rejected", REJECTED, 0, LocalDate.now().minusDays(1));
        insert(author, "content_off", OFF, 0, LocalDate.now().minusDays(1));
        insert(author, "content_deleted", APPROVED, 1, LocalDate.now().minusDays(1));
        insertArticle(author, 1L, "content_today", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 0, 0, 0, 0, today);

        JsonNode analysis = data("/api/admin/analysis/overview", "");
        JsonNode board = data("/api/admin/stats/overview", "");

        assertThat(analysis.path("range").asText()).isEqualTo("30d");
        long dbTotal = jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE deleted = 0", Long.class);
        assertThat(analysis.path("articleTotal").asLong()).isEqualTo(dbTotal);
        // 窗口外旧数据也计入总数：与看板同一时点、同一口径。
        assertThat(analysis.path("articleTotal").asLong()).isEqualTo(board.path("articleTotal").asLong());
        assertThat(analysis.path("articleTotal").asLong()).isEqualTo(7);
        assertThat(analysis.path("articleTotal").asLong())
                .isEqualTo(jdbc.queryForList("SELECT id FROM article WHERE deleted = 0", Long.class)
                        .size());
        // 不变量：五态分布之和恒等于攻略总数。
        long sum = 0;
        for (String field : List.of("draft", "pending", "approved", "rejected", "off")) {
            long expected = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE deleted = 0 AND status = ?",
                    Long.class, statusOf(field));
            assertThat(analysis.path("statusDistribution").path(field).asLong())
                    .as("五态字段 %s 与 JDBC 直查一致", field)
                    .isEqualTo(expected);
            sum += analysis.path("statusDistribution").path(field).asLong();
        }
        assertThat(sum).isEqualTo(analysis.path("articleTotal").asLong());
        // 两个页面不互相矛盾：同一时点的五态分布也逐字段相等。
        assertThat(analysis.path("statusDistribution")).isEqualTo(board.path("statusDistribution"));
    }

    // ------------------------------------------------------ TOP10：排序与可见性

    @Test
    void topTenMatchesHotFormulaAndExcludesNonVisible() throws Exception {
        long author = registerUser("content_hot");
        String today = LocalDate.now().atStartOfDay().plusHours(1).format(STAMP);

        // 12 条前台可见攻略：热度（like + collect）从 12 递减，浏览量递增，验证最热公式名次。
        for (int i = 1; i <= 12; i++) {
            insertArticle(author, 1L, "content_hot_visible_" + i, "正文", "正文", null, 3, 1000,
                    APPROVED, null, 0, i, 13 - i, 0, 0, today);
        }
        // 同热度时按 view_count DESC、再按 id DESC 破缺。
        insertArticle(author, 1L, "content_hot_tie_high_view", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 200, 7, 7, 0, today);
        insertArticle(author, 1L, "content_hot_tie_low_view", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 1, 7, 7, 0, today);

        // 草稿 / 待审 / 驳回 / 下架 / 已删：给足热度也不得出现在 TOP10。
        long draft = insertArticle(author, 1L, "content_hot_draft", "正文", "正文", null, 3, 1000,
                DRAFT, null, 0, 0, 999, 999, 0, today);
        long pending = insertArticle(author, 1L, "content_hot_pending", "正文", "正文", null, 3, 1000,
                PENDING, null, 0, 0, 999, 999, 0, today);
        long rejected = insertArticle(author, 1L, "content_hot_rejected", "正文", "正文", null, 3, 1000,
                REJECTED, "不合规", 0, 0, 999, 999, 0, today);
        long off = insertArticle(author, 1L, "content_hot_off", "正文", "正文", null, 3, 1000,
                OFF, "已下架", 0, 0, 999, 999, 0, today);
        long deleted = insertArticle(author, 1L, "content_hot_deleted", "正文", "正文", null, 3, 1000,
                APPROVED, null, 1, 0, 999, 999, 0, today);

        JsonNode all = data("/api/admin/analysis/topArticles", "?range=all");
        JsonNode articles = all.path("articles");
        assertThat(all.path("range").asText()).isEqualTo("all");
        assertThat(articles.size()).isEqualTo(10);

        List<Long> expectedIds = jdbc.queryForList(
                "SELECT id FROM article WHERE status = 2 AND deleted = 0"
                        + " ORDER BY (like_count + collect_count) DESC, view_count DESC, id DESC"
                        + " LIMIT 10",
                Long.class);
        assertThat(articleIds(articles)).isEqualTo(expectedIds);
        assertThat(articleIds(articles)).doesNotContain(draft, pending, rejected, off, deleted);

        // 「全部」与看板同一口径：同一时点两个页面的 TOP10 id 序列相等。
        assertThat(articleIds(articles))
                .isEqualTo(articleIds(data("/api/admin/stats/overview", "").path("topArticles")));

        articles.forEach(node -> {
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

    @Test
    void switchingRangeChangesTopArticles() throws Exception {
        long author = registerUser("content_window");
        LocalDate today = LocalDate.now();
        long outside = insert(author, "content_window_outside", APPROVED, 0, today.minusDays(45),
                100, 100);
        long mid = insert(author, "content_window_mid", APPROVED, 0, today.minusDays(10),
                50, 40);
        long recent = insert(author, "content_window_recent", APPROVED, 0, today.minusDays(1),
                1, 1);

        assertThat(articleIds(data("/api/admin/analysis/topArticles", "?range=7d")
                .path("articles"))).containsExactly(recent);
        assertThat(articleIds(data("/api/admin/analysis/topArticles", "?range=30d")
                .path("articles"))).containsExactly(mid, recent);
        assertThat(articleIds(data("/api/admin/analysis/topArticles", "?range=all")
                .path("articles"))).containsExactly(outside, mid, recent);
    }

    // -------------------------------------------------------------- 鉴权与只读

    @Test
    void contentEndpointsAreAdminOnly() throws Exception {
        String userToken = registerAndLogin("content_reader", "123456");
        for (String path : List.of("/api/admin/analysis/overview", "/api/admin/analysis/topArticles")) {
            assertErrorEnvelope(getWithToken(path, null), 401);
            assertErrorEnvelope(getWithToken(path, userToken), 403);
            assertThat(getWithToken(path, adminToken()).getStatusCodeValue()).isEqualTo(200);
        }
    }

    @Test
    void contentEndpointsAreReadOnlyAndDoNotTouchCounters() throws Exception {
        long author = registerUser("content_readonly");
        long articleId = insert(author, "content_readonly_article", APPROVED, 0,
                LocalDate.now().minusDays(2), 3, 2);
        jdbc.update("UPDATE article SET view_count = 7 WHERE id = ?", articleId);

        long articleRows = jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class);
        long userRows = jdbc.queryForObject("SELECT COUNT(*) FROM user", Long.class);

        data("/api/admin/analysis/overview", "");
        data("/api/admin/analysis/topArticles", "");
        data("/api/admin/analysis/topArticles", "?range=all");

        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?",
                Integer.class, articleId)).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(articleRows);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user", Long.class)).isEqualTo(userRows);
    }

    @Test
    void invalidRangeIsRejectedOnContentEndpoints() throws Exception {
        for (String path : List.of("/api/admin/analysis/overview", "/api/admin/analysis/topArticles")) {
            ResponseEntity<String> response = getWithToken(path + "?range=90d", adminToken());
            assertErrorEnvelope(response, 400);
            assertThat(body(response).path("message").asText()).contains("时间范围");
        }
    }

    // ------------------------------------------------------------------- 工具

    private long insert(long userId, String title, int status, int deleted, LocalDate day) {
        return insert(userId, title, status, deleted, day, 0, 0);
    }

    private long insert(long userId, String title, int status, int deleted, LocalDate day,
                        int likeCount, int collectCount) {
        return insertArticle(userId, 1L, title, "正文", "正文", null, 3, 1000, status,
                status == REJECTED ? "不合规" : null, deleted, 0, likeCount, collectCount, 0,
                day.atTime(10, 0).format(STAMP));
    }

    private JsonNode data(String path, String query) throws Exception {
        ResponseEntity<String> response = getWithToken(path + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private List<Long> articleIds(JsonNode articles) {
        List<Long> ids = new ArrayList<>();
        articles.forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }

    private int statusOf(String field) {
        return switch (field) {
            case "draft" -> DRAFT;
            case "pending" -> PENDING;
            case "approved" -> APPROVED;
            case "rejected" -> REJECTED;
            case "off" -> OFF;
            default -> throw new IllegalArgumentException(field);
        };
    }
}
