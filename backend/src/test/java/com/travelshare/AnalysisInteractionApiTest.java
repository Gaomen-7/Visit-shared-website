package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 05：分析页互动维度——点赞 / 收藏 / 评论趋势与互动率（FR-STATS-01）。
 *
 * <p>口径（GDD §7.1）：三类互动按各自 create_time 日期分桶（评论剔除已逻辑删）；
 * 互动率 =（点赞 + 收藏 + 评论总数）/ 浏览量总数，统计范围为未删除全状态攻略，分母为 0 时记 0。
 *
 * <p>断言基准一律是 JdbcTemplate 直查库的真实聚合，沿用 02 定调的双口径写法。
 */
class AnalysisInteractionApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ----------------------------------------------------------- 互动量趋势

    @Test
    void interactionTrendBucketsEqualDirectDatabaseDailyCounts() throws Exception {
        long author = registerUser("inter_trend_author");
        long reader = registerUser("inter_trend_reader");
        LocalDate today = LocalDate.now();
        long approved = insertApproved(author, "inter_trend_approved", todayNoon());
        long second = insertApproved(reader, "inter_trend_second", todayNoon());

        // 点赞：今天 2 条（同日累加）、窗口内第 10 天 1 条；第 30 天在 30d 窗口外（首日为今天-29）。
        likeAt(author, approved, today.atTime(10, 0));
        likeAt(reader, approved, today.atTime(11, 0));
        likeAt(author, second, today.minusDays(10).atTime(9, 0));
        likeAt(reader, second, today.minusDays(30).atTime(9, 0));

        // 收藏：今天 1 条、第 3 天 1 条。
        collectAt(author, approved, today.atTime(12, 0));
        collectAt(reader, approved, today.minusDays(3).atTime(9, 0));

        // 评论：今天 2 条（其中 1 条已逻辑删，不计）；第 5 天 1 条；第 6 天只有一条已逻辑删评论（桶应为 0）。
        commentAt(approved, author, 0, today.atTime(13, 0));
        commentAt(approved, reader, 1, today.atTime(14, 0));
        commentAt(approved, author, 0, today.minusDays(5).atTime(9, 0));
        commentAt(approved, reader, 1, today.minusDays(6).atTime(9, 0));

        JsonNode data = trend("");
        JsonNode dates = data.path("dates");
        JsonNode likeCounts = data.path("likeCounts");
        JsonNode collectCounts = data.path("collectCounts");
        JsonNode commentCounts = data.path("commentCounts");
        assertThat(dates.size()).isEqualTo(30);
        assertThat(likeCounts.size()).isEqualTo(dates.size());
        assertThat(collectCounts.size()).isEqualTo(dates.size());
        assertThat(commentCounts.size()).isEqualTo(dates.size());

        long likeSum = 0;
        long collectSum = 0;
        long commentSum = 0;
        for (int i = 0; i < dates.size(); i++) {
            String day = dates.get(i).asText();
            long expectedLikes = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM like_record WHERE DATE(create_time) = ?", Long.class, day);
            long expectedCollects = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM collect_record WHERE DATE(create_time) = ?", Long.class, day);
            long expectedComments = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM comment WHERE deleted = 0 AND DATE(create_time) = ?",
                    Long.class, day);
            assertThat(likeCounts.get(i).asLong())
                    .as("点赞第 %d 桶（%s）与 JDBC 直查一致", i, day)
                    .isEqualTo(expectedLikes);
            assertThat(collectCounts.get(i).asLong())
                    .as("收藏第 %d 桶（%s）与 JDBC 直查一致", i, day)
                    .isEqualTo(expectedCollects);
            assertThat(commentCounts.get(i).asLong())
                    .as("评论第 %d 桶（%s）与 JDBC 直查一致（已逻辑删不计）", i, day)
                    .isEqualTo(expectedComments);
            likeSum += likeCounts.get(i).asLong();
            collectSum += collectCounts.get(i).asLong();
            commentSum += commentCounts.get(i).asLong();
        }

        // 窗口内：点赞 3（今天 2 + 第 10 天 1，第 30 天 1 条在窗口外）、收藏 2、评论 2（今天 1 + 第 5 天 1）。
        assertThat(likeSum).isEqualTo(3L);
        assertThat(collectSum).isEqualTo(2L);
        assertThat(commentSum).isEqualTo(2L);

        int todayIndex = indexOfDay(dates, today.toString());
        assertThat(todayIndex).isNotNegative();
        assertThat(likeCounts.get(todayIndex).asLong()).isEqualTo(2L);
        assertThat(commentCounts.get(todayIndex).asLong()).isEqualTo(1L);

        int deletedOnlyDay = indexOfDay(dates, today.minusDays(6).toString());
        assertThat(deletedOnlyDay).isNotNegative();
        assertThat(commentCounts.get(deletedOnlyDay).asLong()).isZero();
    }

    // ------------------------------------------------------- 时间范围语义

    @Test
    void switchingRangeRefetchesInteractionTrendWithinSelectedWindow() throws Exception {
        long author = registerUser("inter_range_author");
        long reader = registerUser("inter_range_reader");
        LocalDate today = LocalDate.now();
        long article = insertApproved(author, "inter_range_article", todayNoon());

        likeAt(author, article, today.minusDays(10).atTime(9, 0));
        likeAt(reader, article, today.minusDays(1).atTime(9, 0));
        collectAt(author, article, today.minusDays(20).atTime(9, 0));
        commentAt(article, author, 0, today.minusDays(1).atTime(9, 0));
        commentAt(article, reader, 1, today.minusDays(1).atTime(10, 0));

        JsonNode seven = trend("?range=7d");
        JsonNode thirty = trend("?range=30d");
        assertThat(seven.path("range").asText()).isEqualTo("7d");
        assertThat(seven.path("dates").size()).isEqualTo(7);
        assertThat(thirty.path("range").asText()).isEqualTo("30d");
        assertThat(thirty.path("dates").size()).isEqualTo(30);

        LocalDateTime sevenStart = today.minusDays(6).atStartOfDay();
        LocalDateTime thirtyStart = today.minusDays(29).atStartOfDay();
        assertThat(countTotal(seven.path("likeCounts"))).isEqualTo(jdbcWindowCount(
                "like_record", "", sevenStart));
        assertThat(countTotal(thirty.path("likeCounts"))).isEqualTo(jdbcWindowCount(
                "like_record", "", thirtyStart));
        assertThat(countTotal(seven.path("collectCounts"))).isEqualTo(jdbcWindowCount(
                "collect_record", "", sevenStart));
        assertThat(countTotal(thirty.path("collectCounts"))).isEqualTo(jdbcWindowCount(
                "collect_record", "", thirtyStart));
        assertThat(countTotal(seven.path("commentCounts"))).isEqualTo(jdbcWindowCount(
                "comment", "deleted = 0 AND ", sevenStart));
        assertThat(countTotal(thirty.path("commentCounts"))).isEqualTo(jdbcWindowCount(
                "comment", "deleted = 0 AND ", thirtyStart));

        // 第 10 天的点赞与第 20 天的收藏只进近 30 天；近 7 天与近 30 天各自重新取数。
        assertThat(countTotal(seven.path("likeCounts"))).isEqualTo(1L);
        assertThat(countTotal(thirty.path("likeCounts"))).isEqualTo(2L);
        assertThat(countTotal(seven.path("collectCounts"))).isZero();
        assertThat(countTotal(thirty.path("collectCounts"))).isEqualTo(1L);
        // 已逻辑删评论在两个窗口都不计。
        assertThat(countTotal(seven.path("commentCounts"))).isEqualTo(1L);
        assertThat(countTotal(thirty.path("commentCounts"))).isEqualTo(1L);
    }

    // ------------------------------------------------------------- 互动率

    @Test
    void interactionRateIsZeroWithoutViews() throws Exception {
        // 分母为 0：库里还没有攻略时互动率记 0（不是 NaN / Infinity）。
        assertThat(overview("").path("interactionRate").asDouble()).isZero();
    }

    @Test
    void interactionRateEqualsDirectDatabaseRatio() throws Exception {
        long author = registerUser("inter_rate_author");
        long reader = registerUser("inter_rate_reader");
        long approved = insertArticle(author, 1L, "rate_approved", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 100, 0, 0, 0, todayNoon());
        long draft = insertArticle(author, 1L, "rate_draft", "正文", "正文", null,
                3, 1000, DRAFT, null, 0, 50, 0, 0, 0, todayNoon());
        long deleted = insertArticle(reader, 1L, "rate_deleted", "正文", "正文", null,
                3, 1000, APPROVED, null, 1, 900, 0, 0, 0, todayNoon());

        // 分子只算挂在未删除全状态攻略上的互动：已删攻略上的 1 赞 / 1 收藏 / 1 评论均不计。
        LocalDateTime noon = LocalDate.now().atTime(12, 0);
        likeAt(author, approved, noon);
        likeAt(reader, approved, noon);
        likeAt(author, draft, noon);
        likeAt(reader, deleted, noon);
        collectAt(author, approved, noon);
        collectAt(reader, deleted, noon);
        commentAt(approved, author, 0, noon);
        commentAt(approved, reader, 1, noon);
        commentAt(draft, reader, 0, noon);
        commentAt(deleted, author, 0, noon);

        long dbLikes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM like_record l"
                        + " JOIN article a ON a.id = l.article_id AND a.deleted = 0",
                Long.class);
        long dbCollects = jdbc.queryForObject(
                "SELECT COUNT(*) FROM collect_record c"
                        + " JOIN article a ON a.id = c.article_id AND a.deleted = 0",
                Long.class);
        long dbComments = jdbc.queryForObject(
                "SELECT COUNT(*) FROM comment cm"
                        + " JOIN article a ON a.id = cm.article_id AND a.deleted = 0"
                        + " WHERE cm.deleted = 0",
                Long.class);
        long dbViews = jdbc.queryForObject(
                "SELECT COALESCE(SUM(view_count), 0) FROM article WHERE deleted = 0", Long.class);

        // 未删除全状态攻略：点赞 3 + 收藏 1 + 评论 2；分母 = 100 + 50（已删攻略的 900 浏览不计）。
        assertThat(dbLikes).isEqualTo(3L);
        assertThat(dbCollects).isEqualTo(1L);
        assertThat(dbComments).isEqualTo(2L);
        assertThat(dbViews).isEqualTo(150L);

        double expectedRate = (dbLikes + dbCollects + dbComments) / (double) dbViews;
        assertThat(expectedRate).isEqualTo(0.04);
        JsonNode data = overview("");
        assertThat(data.path("interactionRate").asDouble())
                .as("互动率 ==（点赞 + 收藏 + 评论）/ 浏览量，与 JDBC 直查一致")
                .isCloseTo(expectedRate, within(1e-9));

        // 全站累计快照：切换时间范围不改变互动率，但每次切范围都重新取数并回显生效范围。
        JsonNode seven = overview("?range=7d");
        assertThat(seven.path("range").asText()).isEqualTo("7d");
        assertThat(seven.path("interactionRate").asDouble()).isCloseTo(expectedRate, within(1e-9));
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode trend(String query) throws Exception {
        return data("/api/admin/analysis/trend", query);
    }

    private JsonNode overview(String query) throws Exception {
        return data("/api/admin/analysis/overview", query);
    }

    private JsonNode data(String path, String query) throws Exception {
        ResponseEntity<String> response = getWithToken(path + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private void likeAt(long userId, long articleId, LocalDateTime at) {
        jdbc.update("INSERT INTO like_record (user_id, article_id, create_time) VALUES (?, ?, ?)",
                userId, articleId, at.format(STAMP));
    }

    private void collectAt(long userId, long articleId, LocalDateTime at) {
        jdbc.update("INSERT INTO collect_record (user_id, article_id, create_time) VALUES (?, ?, ?)",
                userId, articleId, at.format(STAMP));
    }

    private void commentAt(long articleId, long userId, int deleted, LocalDateTime at) {
        jdbc.update("INSERT INTO comment (article_id, user_id, content, deleted, create_time)"
                        + " VALUES (?, ?, ?, ?, ?)",
                articleId, userId, "评论", deleted, at.format(STAMP));
    }

    private String todayNoon() {
        return LocalDate.now().atTime(12, 0).format(STAMP);
    }

    private int indexOfDay(JsonNode dates, String day) {
        for (int i = 0; i < dates.size(); i++) {
            if (dates.get(i).asText().equals(day)) {
                return i;
            }
        }
        return -1;
    }

    private long countTotal(JsonNode numbers) {
        long total = 0;
        for (JsonNode number : numbers) {
            total += number.asLong();
        }
        return total;
    }

    /** JDBC 直查基准：某张行为表在 {start, 明天 00:00) 窗口内的计数；额外条件用于剔除已逻辑删评论。 */
    private long jdbcWindowCount(String table, String extraCondition, LocalDateTime start) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + extraCondition + "create_time >= ?",
                Long.class, start.format(STAMP));
    }
}
