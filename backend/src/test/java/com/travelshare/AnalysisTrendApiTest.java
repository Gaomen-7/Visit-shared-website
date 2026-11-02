package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 02：数据分析页骨架与发布量趋势（FR-STATS-01）。
 *
 * <p>这是 stats 模块的模式票：这里固化「HTTP 响应 vs JdbcTemplate 直查」的双口径断言写法、
 * range 三值语义、按天分桶补 0 与「全部」起点口径；后续维度票照此追加。
 */
class AnalysisTrendApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ------------------------------------------------------------- 分桶与双口径

    @Test
    void trendBucketsEqualDirectDatabaseDailyCounts() throws Exception {
        long author = registerUser("trend_group");
        LocalDate today = LocalDate.now();

        // 覆盖 30 天窗口首日、窗口内多个天、今天；五态都计（未删除全状态）。
        insert(author, "trend_first_day", APPROVED, 0, today.minusDays(29));
        insert(author, "trend_draft", DRAFT, 0, today.minusDays(20));
        insert(author, "trend_pending", PENDING, 0, today.minusDays(20));
        insert(author, "trend_approved", APPROVED, 0, today.minusDays(10));
        insert(author, "trend_today_a", APPROVED, 0, today);
        insert(author, "trend_today_b", REJECTED, 0, today);
        // 已删行不计入发布量；窗口外的行不进入分桶。
        insert(author, "trend_deleted", APPROVED, 1, today.minusDays(5));
        insert(author, "trend_outside", APPROVED, 0, today.minusDays(30));

        JsonNode data = trend("");

        assertThat(data.path("range").asText()).isEqualTo("30d");
        JsonNode dates = data.path("dates");
        JsonNode counts = data.path("articleCounts");
        assertThat(dates.size()).isEqualTo(30);
        assertThat(dates.get(0).asText()).isEqualTo(today.minusDays(29).toString());
        assertThat(dates.get(29).asText()).isEqualTo(today.toString());

        long sum = 0;
        for (int i = 0; i < dates.size(); i++) {
            String day = dates.get(i).asText();
            long expected = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE deleted = 0 AND DATE(create_time) = ?",
                    Long.class, day);
            assertThat(counts.get(i).asLong())
                    .as("第 %d 桶（%s）与 JDBC 直查一致", i, day)
                    .isEqualTo(expected);
            sum += counts.get(i).asLong();
        }
        // 窗口内共 6 篇（已删 1 篇与窗口外 1 篇都不计）。
        assertThat(sum).isEqualTo(6);
    }

    @Test
    void zeroFilledDaysAreContinuousAndComplete() throws Exception {
        long author = registerUser("trend_zero");
        LocalDate today = LocalDate.now();
        insert(author, "trend_zero_a", APPROVED, 0, today.minusDays(2));
        insert(author, "trend_zero_b", DRAFT, 0, today.minusDays(2));
        insert(author, "trend_zero_today", APPROVED, 0, today);

        JsonNode data = trend("");
        JsonNode dates = data.path("dates");
        JsonNode counts = data.path("articleCounts");
        assertThat(dates.size()).isEqualTo(30);
        assertThat(counts.size()).isEqualTo(30);

        for (int i = 0; i < dates.size(); i++) {
            LocalDate day = LocalDate.parse(dates.get(i).asText());
            long expected = 0L;
            if (day.equals(today.minusDays(2))) {
                expected = 2L;
            } else if (day.equals(today)) {
                expected = 1L;
            }
            assertThat(counts.get(i).asLong()).as("缺数据的天补 0（%s）", day).isEqualTo(expected);
            if (i > 0) {
                assertThat(day).isEqualTo(LocalDate.parse(dates.get(i - 1).asText()).plusDays(1));
            }
        }
    }

    // --------------------------------------------------------------- range 语义

    @Test
    void missingRangeBehavesAsExplicitThirtyDays() throws Exception {
        long author = registerUser("trend_default");
        insert(author, "trend_default_a", APPROVED, 0, LocalDate.now().minusDays(3));

        JsonNode withoutRange = trend("");
        JsonNode explicitThirty = trend("?range=30d");

        assertThat(withoutRange.path("range").asText()).isEqualTo("30d");
        assertThat(withoutRange).isEqualTo(explicitThirty);
    }

    @Test
    void invalidRangeIsRejectedWith400EnvelopeAndNeverFallsBack() throws Exception {
        for (String badRange : List.of("?range=90d", "?range=", "?range=ALL")) {
            ResponseEntity<String> response =
                    getWithToken("/api/admin/analysis/trend" + badRange, adminToken());
            assertErrorEnvelope(response, 400);
            assertThat(body(response).path("message").asText()).contains("时间范围");
        }
    }

    @Test
    void switchingRangeChangesResult() throws Exception {
        long author = registerUser("trend_window");
        LocalDate today = LocalDate.now();
        insert(author, "trend_window_old", APPROVED, 0, today.minusDays(10));
        insert(author, "trend_window_new", APPROVED, 0, today.minusDays(1));

        JsonNode seven = trend("?range=7d");
        JsonNode thirty = trend("?range=30d");

        assertThat(seven.path("range").asText()).isEqualTo("7d");
        assertThat(seven.path("dates").size()).isEqualTo(7);
        assertThat(countTotal(seven.path("articleCounts"))).isEqualTo(1);

        assertThat(thirty.path("range").asText()).isEqualTo("30d");
        assertThat(thirty.path("dates").size()).isEqualTo(30);
        assertThat(countTotal(thirty.path("articleCounts"))).isEqualTo(2);
    }

    @Test
    void allRangeStartsAtEarliestArticleDay() throws Exception {
        long author = registerUser("trend_all");
        LocalDate today = LocalDate.now();
        insert(author, "trend_all_earliest", APPROVED, 0, today.minusDays(45));
        insert(author, "trend_all_middle", DRAFT, 0, today.minusDays(3));
        insert(author, "trend_all_today", APPROVED, 0, today);

        JsonNode data = trend("?range=all");
        JsonNode dates = data.path("dates");

        String earliestDay = jdbc.queryForObject(
                "SELECT DATE_FORMAT(MIN(create_time), '%Y-%m-%d') FROM article WHERE deleted = 0",
                String.class);
        assertThat(dates.get(0).asText()).isEqualTo(earliestDay);
        assertThat(dates.get(dates.size() - 1).asText()).isEqualTo(today.toString());
        assertThat(dates.size())
                .isEqualTo(ChronoUnit.DAYS.between(LocalDate.parse(earliestDay), today) + 1);
        assertThat(data.path("articleCounts").get(0).asLong()).isEqualTo(1);
        assertThat(countTotal(data.path("articleCounts"))).isEqualTo(3);
    }

    // ------------------------------------------------------------- 鉴权与只读

    @Test
    void trendIsAdminOnly() throws Exception {
        assertErrorEnvelope(getWithToken("/api/admin/analysis/trend", null), 401);

        String userToken = registerAndLogin("trend_reader", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/analysis/trend", userToken), 403);

        assertThat(getWithToken("/api/admin/analysis/trend", adminToken()).getStatusCodeValue())
                .isEqualTo(200);
    }

    @Test
    void trendIsReadOnlyAndDoesNotTouchCounters() throws Exception {
        long author = registerUser("trend_readonly");
        long articleId = insert(author, "trend_readonly_article", APPROVED, 0,
                LocalDate.now().minusDays(2));
        jdbc.update("UPDATE article SET view_count = 7, like_count = 3, collect_count = 2,"
                + " comment_count = 1 WHERE id = ?", articleId);

        long articleRows = jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class);
        long userRows = jdbc.queryForObject("SELECT COUNT(*) FROM user", Long.class);
        long likeRows = jdbc.queryForObject("SELECT COUNT(*) FROM like_record", Long.class);
        long collectRows = jdbc.queryForObject("SELECT COUNT(*) FROM collect_record", Long.class);
        long commentRows = jdbc.queryForObject("SELECT COUNT(*) FROM comment", Long.class);

        trend("");
        trend("?range=7d");
        trend("?range=all");

        // 纯只读聚合：不产生写动作，也不走前台详情读路径（不会累加浏览量）。
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?",
                Integer.class, articleId)).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT like_count FROM article WHERE id = ?",
                Integer.class, articleId)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT collect_count FROM article WHERE id = ?",
                Integer.class, articleId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT comment_count FROM article WHERE id = ?",
                Integer.class, articleId)).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(articleRows);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user", Long.class)).isEqualTo(userRows);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM like_record", Long.class)).isEqualTo(likeRows);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM collect_record", Long.class))
                .isEqualTo(collectRows);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment", Long.class)).isEqualTo(commentRows);
    }

    // ------------------------------------------------------------------- 工具

    private long insert(long userId, String title, int status, int deleted, LocalDate day) {
        return insertArticle(userId, 1L, title, "正文", "正文", null, 3, 1000, status,
                status == REJECTED ? "不合规" : null, deleted, 0, 0, 0, 0,
                day.atTime(10, 0).format(STAMP));
    }

    private JsonNode trend(String query) throws Exception {
        ResponseEntity<String> response =
                getWithToken("/api/admin/analysis/trend" + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private long countTotal(JsonNode numbers) {
        long total = 0;
        for (JsonNode number : numbers) {
            total += number.asLong();
        }
        return total;
    }
}
