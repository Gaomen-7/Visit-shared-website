package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 06：分析页内容画像维度——标签词云、目的地热度与发布时段热力（FR-STATS-01）。
 *
 * <p>口径（GDD §7.1）：仅统计前台可见攻略。标签词云 = article_tag ⋈ tag 分组计数（标签未逻辑删），
 * TOP 30；目的地热度 = 按 destination_id 计数 DESC、并列 id ASC，TOP 10；
 * 发布时段热力 = create_time 的「周几 × 小时」7×24 交叉计数，受所选时间范围约束。
 *
 * <p>断言基准一律是 JdbcTemplate 直查库的真实聚合，沿用 02 定调的双口径写法。
 */
class AnalysisProfileApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ------------------------------------------------------------- 标签词云

    @Test
    void tagCloudMatchesDirectDatabaseCountsAndOnlyIncludesVisibleArticles() throws Exception {
        long author = registerUser("profile_tag_author");
        String today = todayNoon();

        // 35 个标签全部挂在一篇前台可见攻略上：验证 TOP 30 截断与并列按 tag_id ASC 破缺。
        for (int tagId = 100; tagId < 135; tagId++) {
            jdbc.update("INSERT INTO tag (id, name, deleted) VALUES (?, ?, 0)", tagId, "标签" + tagId);
        }
        long visible = insertApproved(author, "profile_tag_visible", today);
        for (int tagId = 100; tagId < 135; tagId++) {
            associateTag(visible, tagId);
        }

        // 非前台可见的攻略即使挂满全部标签，也不得进入词云。
        long draft = insertWithStatus(author, "profile_tag_draft", DRAFT, null);
        long pending = insertWithStatus(author, "profile_tag_pending", PENDING, null);
        long rejected = insertWithStatus(author, "profile_tag_rejected", REJECTED, "不合规");
        long off = insertWithStatus(author, "profile_tag_off", OFF, "已下架");
        long deleted = insertArticle(author, 1L, "profile_tag_deleted", "正文", "正文", null,
                3, 1000, APPROVED, null, 1, 0, 0, 0, 0, today);
        for (long invisible : List.of(draft, pending, rejected, off, deleted)) {
            for (int tagId = 100; tagId < 135; tagId++) {
                associateTag(invisible, tagId);
            }
        }

        // 逻辑删标签：即便挂在可见攻略上也不计入。
        jdbc.update("INSERT INTO tag (id, name, deleted) VALUES (?, ?, 1)", 200, "已删标签");
        associateTag(visible, 200);

        JsonNode data = data("/api/admin/analysis/tagCloud", "?range=all");
        JsonNode tags = data.path("tags");
        assertThat(data.path("range").asText()).isEqualTo("all");
        assertThat(tags.size()).isEqualTo(30);

        List<Map<String, Object>> expected = jdbc.queryForList(
                "SELECT t.name AS name, COUNT(*) AS `value`"
                        + " FROM article_tag atg"
                        + " INNER JOIN tag t ON t.id = atg.tag_id AND t.deleted = 0"
                        + " INNER JOIN article a ON a.id = atg.article_id"
                        + " WHERE a.status = 2 AND a.deleted = 0"
                        + " GROUP BY atg.tag_id, t.name"
                        + " ORDER BY `value` DESC, atg.tag_id ASC"
                        + " LIMIT 30");
        assertThat(tags.size()).isEqualTo(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            assertThat(tags.get(i).path("name").asText())
                    .as("第 %d 项标签名与 JDBC 直查一致", i)
                    .isEqualTo(expected.get(i).get("name"));
            assertThat(tags.get(i).path("value").asLong())
                    .as("第 %d 项标签计数与 JDBC 直查一致", i)
                    .isEqualTo(((Number) expected.get(i).get("value")).longValue());
        }
        assertThat(tags.get(0).path("name").asText()).isEqualTo("标签100");
    }

    // ----------------------------------------------------------- 目的地热度

    @Test
    void destinationRankMatchesDirectDatabaseCountsAndOnlyIncludesVisibleArticles() throws Exception {
        long author = registerUser("pf_dest_author");
        String today = todayNoon();
        // 12 个目的地：100 号 3 篇、101 号 2 篇，其余 1 篇；并列按 destination_id ASC。
        for (int destinationId = 100; destinationId < 112; destinationId++) {
            jdbc.update("INSERT INTO destination (id, name, sort, deleted) VALUES (?, ?, ?, 0)",
                    destinationId, "目的地" + destinationId, destinationId);
        }
        for (int i = 0; i < 3; i++) {
            insertVisibleAt(author, 100L, "profile_destination_100_" + i, today);
        }
        for (int i = 0; i < 2; i++) {
            insertVisibleAt(author, 101L, "profile_destination_101_" + i, today);
        }
        for (int destinationId = 102; destinationId < 112; destinationId++) {
            insertVisibleAt(author, destinationId, "profile_destination_" + destinationId, today);
        }

        // 非前台可见攻略：即使目的地 100 再多 5 篇，也不计入热度。
        for (int i = 0; i < 5; i++) {
            insertArticle(author, 100L, "profile_destination_draft_" + i, "正文", "正文", null,
                    3, 1000, DRAFT, null, 0, 0, 0, 0, 0, today);
        }
        // 无目的地的可见攻略不构成「目的地热度」。
        insertArticle(author, null, "profile_destination_none", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, today);

        JsonNode data = data("/api/admin/analysis/destinationRank", "?range=all");
        JsonNode destinations = data.path("destinations");
        assertThat(data.path("range").asText()).isEqualTo("all");
        assertThat(destinations.size()).isEqualTo(10);

        List<Map<String, Object>> expected = jdbc.queryForList(
                "SELECT a.destination_id AS destinationId, d.name AS name, COUNT(*) AS `count`"
                        + " FROM article a"
                        + " INNER JOIN destination d ON d.id = a.destination_id"
                        + " WHERE a.status = 2 AND a.deleted = 0"
                        + " GROUP BY a.destination_id, d.name"
                        + " ORDER BY `count` DESC, a.destination_id ASC"
                        + " LIMIT 10");
        assertThat(destinations.size()).isEqualTo(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            assertThat(destinations.get(i).path("destinationId").asLong())
                    .as("第 %d 名目的地 id 与 JDBC 直查一致", i + 1)
                    .isEqualTo(((Number) expected.get(i).get("destinationId")).longValue());
            assertThat(destinations.get(i).path("name").asText())
                    .isEqualTo(expected.get(i).get("name"));
            assertThat(destinations.get(i).path("count").asLong())
                    .isEqualTo(((Number) expected.get(i).get("count")).longValue());
        }
        // 排名首位是 100（3 篇），第二名是 101（2 篇）；草稿未把 100 抬到 8 篇。
        assertThat(destinations.get(0).path("destinationId").asLong()).isEqualTo(100L);
        assertThat(destinations.get(0).path("count").asLong()).isEqualTo(3L);
        assertThat(destinations.get(1).path("destinationId").asLong()).isEqualTo(101L);
        assertThat(destinations.get(1).path("count").asLong()).isEqualTo(2L);
    }

    // --------------------------------------------------------- 发布时段热力

    @Test
    void activeHourMatchesDirectDatabaseWeekdayHourGridAndRespectsRange() throws Exception {
        long author = registerUser("profile_hour_author");
        LocalDate today = LocalDate.now();
        String todayNoon = today.atTime(12, 0).format(STAMP);

        // 今天 12:00 两篇（同格累加）、今天 03:00 一篇；第 10 天 09:00 一篇；第 40 天一篇（30d 窗口外）。
        insertApproved(author, "profile_hour_today_1200_a", todayNoon);
        insertApproved(author, "profile_hour_today_1200_b", today.atTime(12, 0).format(STAMP));
        insertApproved(author, "profile_hour_today_0300", today.atTime(3, 0).format(STAMP));
        insertApproved(author, "profile_hour_day10_0900", today.minusDays(10).atTime(9, 0).format(STAMP));
        insertApproved(author, "profile_hour_day40", today.minusDays(40).atTime(18, 0).format(STAMP));

        // 非前台可见攻略：落在今天 03:00 这一格也不得计入。
        insertArticle(author, 1L, "profile_hour_draft", "正文", "正文", null,
                3, 1000, DRAFT, null, 0, 0, 0, 0, 0, today.atTime(3, 0).format(STAMP));

        JsonNode thirty = data("/api/admin/analysis/activeHour", "?range=30d");
        JsonNode cells = thirty.path("cells");
        assertThat(thirty.path("range").asText()).isEqualTo("30d");
        assertThat(thirty.path("weekdays")).hasSize(7);
        assertThat(thirty.path("hours")).hasSize(24);
        assertThat(cells.size()).isEqualTo(7 * 24);

        LocalDateTime thirtyStart = today.minusDays(29).atStartOfDay();
        LocalDateTime endExclusive = today.plusDays(1).atStartOfDay();
        Map<String, Long> expected = jdbcHourCounts(thirtyStart, endExclusive);
        for (JsonNode cell : cells) {
            int weekday = cell.path("weekday").asInt();
            int hour = cell.path("hour").asInt();
            long count = cell.path("count").asLong();
            assertThat(count)
                    .as("格子（周 %d %d 时）与 JDBC 直查一致", weekday, hour)
                    .isEqualTo(expected.getOrDefault(weekday + ":" + hour, 0L));
        }

        // 今天 12:00 同格 2 篇；03:00 只算可见的 1 篇（草稿不计）。
        int todayWeekday = weekdayOf(today.atTime(12, 0));
        assertThat(cellCount(cells, todayWeekday, 12)).isEqualTo(2L);
        assertThat(cellCount(cells, weekdayOf(today.atTime(3, 0)), 3)).isEqualTo(1L);
        // 第 10 天在近 30 天内、近 7 天外；第 40 天两个窗口都不在。
        assertThat(cellCount(cells, weekdayOf(today.minusDays(10).atTime(9, 0)), 9)).isEqualTo(1L);
        assertThat(cellCount(cells, weekdayOf(today.minusDays(40).atTime(18, 0)), 18)).isZero();

        JsonNode seven = data("/api/admin/analysis/activeHour", "?range=7d");
        assertThat(seven.path("range").asText()).isEqualTo("7d");
        assertThat(seven.path("cells").size()).isEqualTo(168);
        // 第 10 天的记录落在近 7 天窗口外，近 7 天该格为 0；切换范围确实重新取数。
        assertThat(cellCount(seven.path("cells"),
                weekdayOf(today.minusDays(10).atTime(9, 0)), 9)).isZero();
        assertThat(cellCount(seven.path("cells"), todayWeekday, 12)).isEqualTo(2L);
    }

    // ------------------------------------------------------- 画像总览与鉴权

    @Test
    void overviewContentProfileMatchesDirectDatabaseDistinctCounts() throws Exception {
        long author = registerUser("pf_overview_author");
        String today = todayNoon();

        long visibleOne = insertVisibleAt(author, 1L, "profile_overview_visible_1", today);
        long visibleTwo = insertVisibleAt(author, 2L, "profile_overview_visible_2", today);
        associateTag(visibleOne, 1L);
        associateTag(visibleOne, 2L);
        associateTag(visibleTwo, 2L);
        // 逻辑删标签不计入种类数。
        jdbc.update("INSERT INTO tag (id, name, deleted) VALUES (?, ?, 1)", 200, "已删标签");
        associateTag(visibleTwo, 200);

        // 非前台可见攻略的标签与目的地都不进画像总览。
        long hidden = insertArticle(author, 3L, "profile_overview_hidden", "正文", "正文", null,
                3, 1000, DRAFT, null, 0, 0, 0, 0, 0, today);
        associateTag(hidden, 3L);

        JsonNode overview = data("/api/admin/analysis/overview", "");
        JsonNode profile = overview.path("contentProfile");
        long dbTagCount = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT atg.tag_id) FROM article_tag atg"
                        + " INNER JOIN tag t ON t.id = atg.tag_id AND t.deleted = 0"
                        + " INNER JOIN article a ON a.id = atg.article_id"
                        + " WHERE a.status = 2 AND a.deleted = 0",
                Long.class);
        long dbDestinationCount = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT destination_id) FROM article"
                        + " WHERE status = 2 AND deleted = 0 AND destination_id IS NOT NULL",
                Long.class);

        assertThat(profile.path("tagCount").asLong())
                .as("标签种类数与 JDBC 直查一致（逻辑删标签不计）")
                .isEqualTo(dbTagCount)
                .isEqualTo(2L);
        assertThat(profile.path("destinationCount").asLong())
                .as("覆盖目的地数与 JDBC 直查一致（草稿目的地不计）")
                .isEqualTo(dbDestinationCount)
                .isEqualTo(2L);
    }

    @Test
    void profileEndpointsAreAdminOnlyAndRejectInvalidRange() throws Exception {
        String userToken = registerAndLogin("profile_reader", "123456");
        for (String path : List.of("/api/admin/analysis/tagCloud",
                "/api/admin/analysis/destinationRank", "/api/admin/analysis/activeHour")) {
            assertErrorEnvelope(getWithToken(path, null), 401);
            assertErrorEnvelope(getWithToken(path, userToken), 403);
            assertThat(getWithToken(path, adminToken()).getStatusCodeValue()).isEqualTo(200);
            ResponseEntity<String> invalid = getWithToken(path + "?range=90d", adminToken());
            assertErrorEnvelope(invalid, 400);
            assertThat(body(invalid).path("message").asText()).contains("时间范围");
        }
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode data(String path, String query) throws Exception {
        ResponseEntity<String> response = getWithToken(path + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private String todayNoon() {
        return LocalDate.now().atTime(12, 0).format(STAMP);
    }

    /** 指定目的地与发布时间的「前台可见」夹具。 */
    private long insertVisibleAt(long userId, long destinationId, String title, String createTime) {
        return insertArticle(userId, destinationId, title, "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, createTime);
    }

    /** JDBC 直查基准：前台可见攻略按 WEEKDAY × HOUR 的交叉计数。 */
    private Map<String, Long> jdbcHourCounts(LocalDateTime start, LocalDateTime endExclusive) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT WEEKDAY(create_time) AS w, HOUR(create_time) AS h, COUNT(*) AS c"
                        + " FROM article"
                        + " WHERE status = 2 AND deleted = 0"
                        + " AND create_time >= ? AND create_time < ?"
                        + " GROUP BY WEEKDAY(create_time), HOUR(create_time)",
                start.format(STAMP), endExclusive.format(STAMP));
        Map<String, Long> counts = new HashMap<>();
        for (Map<String, Object> row : rows) {
            counts.put(((Number) row.get("w")).intValue() + ":" + ((Number) row.get("h")).intValue(),
                    ((Number) row.get("c")).longValue());
        }
        return counts;
    }

    private int weekdayOf(LocalDateTime time) {
        return jdbc.queryForObject("SELECT WEEKDAY(?)", Integer.class, time.format(STAMP));
    }

    private long cellCount(JsonNode cells, int weekday, int hour) {
        for (JsonNode cell : cells) {
            if (cell.path("weekday").asInt() == weekday && cell.path("hour").asInt() == hour) {
                return cell.path("count").asLong();
            }
        }
        return -1L;
    }
}
