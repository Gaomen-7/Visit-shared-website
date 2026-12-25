package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * P1-2 可视化看板聚合接口（GET /api/admin/stats/charts）真库集成测试。
 *
 * <p>覆盖：ADMIN 档权限（游客 401 / 普通用户 403 / 管理员 200）与 days 参数边界（仅 7 / 30，缺省 7）；
 * 空库零值补零（连续 7/30 天趋势、固定 5 项五态全 0、两个排行空数组、数值零 null）；
 * 全维度真库对账（跨天与空白日补 0、已删用户/攻略/目的地/标签排除、禁用用户计入、非公开态不计入目的地与标签排行、
 * 同值 id ASC 破缺、TOP 8 / TOP 10 截断，以及与 overview 的今日新增、攻略总数严格恒等）。
 */
class AdminStatsChartsApiTest extends ReadApiTestSupport {

    private static final String CHARTS = "/api/admin/stats/charts";
    private static final String OVERVIEW = "/api/admin/stats/overview";

    private static final Set<String> CHARTS_FIELDS = new HashSet<>(Arrays.asList(
            "trend", "articleStatusDistribution", "destinationRank", "tagRank"));
    private static final String[] STATUS_LABELS = {"草稿", "待审", "已通过", "已驳回", "已下架"};

    // ------------------------------------------------------------------
    // 1. 权限与 days 参数边界
    // ------------------------------------------------------------------

    @Test
    void permissionAndDaysBoundary() throws Exception {
        assertErrorEnvelope(getWithToken(CHARTS, null), 401);
        assertErrorEnvelope(getWithToken(CHARTS + "?days=7", null), 401);

        String userToken = registerAndLogin("charts_user", "123456");
        assertErrorEnvelope(getWithToken(CHARTS, userToken), 403);

        String admin = adminToken();
        assertErrorEnvelope(getWithToken(CHARTS + "?days=0", admin), 400);
        assertErrorEnvelope(getWithToken(CHARTS + "?days=15", admin), 400);
        assertErrorEnvelope(getWithToken(CHARTS + "?days=-7", admin), 400);
        assertErrorEnvelope(getWithToken(CHARTS + "?days=abc", admin), 400);

        JsonNode defaultData = okData(CHARTS, admin);
        assertFieldSet(defaultData, CHARTS_FIELDS);
        assertThat(defaultData.path("trend").size()).isEqualTo(7);
        assertThat(okData(CHARTS + "?days=7", admin).path("trend").size()).isEqualTo(7);

        JsonNode d30 = okData(CHARTS + "?days=30", admin);
        assertThat(d30.path("trend").size()).isEqualTo(30);
        assertThat(d30.path("articleStatusDistribution").size()).isEqualTo(5);
    }

    // ------------------------------------------------------------------
    // 2. 空库零值边界
    // ------------------------------------------------------------------

    @Test
    void emptyDatabaseZeroBaseline() throws Exception {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isZero();

        String admin = adminToken();
        JsonNode overview = okData(OVERVIEW, admin);
        for (int days : new int[] {7, 30}) {
            JsonNode data = okData(CHARTS + "?days=" + days, admin);
            assertChartsNonNull(data);
            assertTrendConsecutiveDays(data.path("trend"), days);

            for (int i = 0; i < days; i++) {
                LocalDate day = LocalDate.now().minusDays(days - 1L - i);
                JsonNode point = data.path("trend").get(i);
                assertThat(point.path("articleCount").asLong()).isZero();
                long sqlUsers = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM `user` WHERE deleted = 0 AND DATE(create_time) = ?",
                        Long.class, java.sql.Date.valueOf(day));
                assertThat(point.path("userCount").asLong()).as("userCount on " + day).isEqualTo(sqlUsers);
            }

            JsonNode last = data.path("trend").get(days - 1);
            assertThat(last.path("userCount").asLong()).isEqualTo(overview.path("todayUserCount").asLong());
            assertThat(last.path("articleCount").asLong()).isEqualTo(overview.path("todayArticleCount").asLong());

            assertEmptyStatusDistribution(data.path("articleStatusDistribution"));
            assertThat(data.path("destinationRank").size()).isZero();
            assertThat(data.path("tagRank").size()).isZero();
        }
    }

    // ------------------------------------------------------------------
    // 3. 全维度真库对账
    // ------------------------------------------------------------------

    @Test
    void fullReconciliationAcrossWindowsDirtyStatesAndTieBreaks() throws Exception {
        String admin = adminToken();
        LocalDate today = LocalDate.now();

        Timestamp originalAdminCreate = jdbc.queryForObject(
                "SELECT create_time FROM `user` WHERE username = ?", Timestamp.class, ADMIN_USERNAME);
        jdbc.update("UPDATE `user` SET create_time = ? WHERE username = ?",
                Timestamp.valueOf(today.minusDays(10).atTime(12, 0)), ADMIN_USERNAME);

        Map<Long, String> tagNames = new HashMap<>();
        Map<Long, String> dstNames = new HashMap<>();

        try {
            // 用户：今日 2 未删（含 1 禁用）+ 1 已删；2 天前 2 未删 + 1 已删；4 天前 1 未删；8 天前 1 未删（仅 30 天窗口）；35 天前 1 未删（窗口外）
            registerUserAt("c_today1", today.atTime(8, 0), 1, 0);
            registerUserAt("c_today2", today.atTime(23, 59), 0, 0);
            registerUserAt("c_today_del", today.atTime(10, 0), 1, 1);
            registerUserAt("c_d2_a", today.minusDays(2).atTime(0, 0), 1, 0);
            registerUserAt("c_d2_b", today.minusDays(2).atTime(23, 59), 1, 0);
            registerUserAt("c_d2_del", today.minusDays(2).atTime(12, 0), 1, 1);
            registerUserAt("c_d4", today.minusDays(4).atTime(12, 0), 1, 0);
            registerUserAt("c_d8", today.minusDays(8).atTime(12, 0), 1, 0);
            registerUserAt("c_d35", today.minusDays(35).atTime(12, 0), 1, 0);

            long uid = userIdOf("c_today1");

            long dstA = insertDst(dstNames, "排行目的地A", 0);
            long dstB = insertDst(dstNames, "排行目的地B", 0);
            long dstC = insertDst(dstNames, "排行目的地C", 0);
            long dstD = insertDst(dstNames, "排行目的地D", 0);
            long dstZero = insertDst(dstNames, "无公开攻略目的地", 0);
            long dstDeleted = insertDst(dstNames, "已删目的地", 1);

            // tag0/tag1 各 3 篇公开；tag2/tag3 各 2 篇公开；tag4..tag11 各 1 篇公开（共 12 个未删标签，TOP10 截断验证）
            long[] tags = new long[12];
            for (int i = 0; i < 12; i++) {
                tags[i] = insertTag("排行标签" + i, 0);
                tagNames.put(tags[i], "排行标签" + i);
            }
            long tagDeleted = insertTag("已删标签", 1);

            LocalDateTime todayNoon = today.atTime(12, 0);
            LocalDateTime d2Noon = today.minusDays(2).atTime(12, 0);
            LocalDateTime d4Noon = today.minusDays(4).atTime(12, 0);
            LocalDateTime d8Noon = today.minusDays(8).atTime(12, 0);

            // dstA：4 篇公开（2 今天 + 1 两天前 + 1 四天前）
            long a1 = addArticle(uid, dstA, 2, 0, todayNoon);
            long a2 = addArticle(uid, dstA, 2, 0, todayNoon.plusHours(2));
            long a3 = addArticle(uid, dstA, 2, 0, d2Noon);
            long a4 = addArticle(uid, dstA, 2, 0, d4Noon);
            linkTags(a1, tags[0], tags[1]);
            linkTags(a2, tags[0], tags[1]);
            linkTags(a3, tags[0]);
            linkTags(a4, tags[1]);

            // dstB：4 篇公开（1 今天 + 3 两天前）→ tag2/tag3 各 2 篇
            long a5 = addArticle(uid, dstB, 2, 0, todayNoon.plusHours(1));
            long a6 = addArticle(uid, dstB, 2, 0, d2Noon.plusHours(1));
            long a7 = addArticle(uid, dstB, 2, 0, d2Noon.plusHours(2));
            addArticle(uid, dstB, 2, 0, d2Noon.plusHours(3));
            linkTags(a5, tags[2], tags[3]);
            linkTags(a6, tags[2]);
            linkTags(a7, tags[3]);

            // dstC：2 篇公开（均在 4 天前）→ tag4..tag11 各 1 篇
            long a9 = addArticle(uid, dstC, 2, 0, d4Noon.plusHours(1));
            long a10 = addArticle(uid, dstC, 2, 0, d4Noon.plusHours(2));
            for (int i = 4; i < 8; i++) {
                linkTag(a9, tags[i]);
            }
            for (int i = 8; i < 12; i++) {
                linkTag(a10, tags[i]);
            }

            // dstD：1 篇公开（8 天前）+ 五态 0–4 各 1 篇今天（非公开 4 篇不计目的地/标签排行，但计入五态与趋势）
            long a11 = addArticle(uid, dstD, 2, 0, d8Noon);
            linkTag(a11, tagDeleted);
            for (int status : new int[] {0, 1, 3, 4}) {
                addArticle(uid, dstD, status, 0, todayNoon.plusHours(3));
            }

            // 干扰项：dstZero（仅草稿与已删公开）、dstDeleted（已删目的地挂公开攻略）、已删标签关联公开攻略、已删攻略关联标签
            addArticle(uid, dstZero, 0, 0, todayNoon);
            addArticle(uid, dstZero, 2, 1, todayNoon);
            long hiddenAtDeletedDst = addArticle(uid, dstDeleted, 2, 0, d2Noon.plusHours(4));
            linkTags(hiddenAtDeletedDst, tags[11], tagDeleted); // 挂在已删目的地但攻略本身公开：只影响 tagRank（tag 口径不看目的地）
            addArticle(uid, dstD, 2, 1, todayNoon);
            long deletedTagLinked = addArticle(uid, dstC, 2, 0, d4Noon.plusHours(3)); // dstC 多 1 篇公开：dstC 总公开 3
            linkTag(deletedTagLinked, tagDeleted);

            // 35 天前未删攻略：30 天趋势不包含，但五态分布与 overview.articleCount 包含
            addArticle(uid, dstD, 1, 0, today.minusDays(35).atTime(12, 0));

            // 独立 SQL 重算预期（不依赖接口 SQL）
            Map<LocalDate, Long> expectedUsers = loadDailyExpected("user");
            Map<LocalDate, Long> expectedArticles = loadDailyExpected("article");
            Map<Long, Long> expectedDstCounts = jdbc.query("SELECT d.id, COUNT(a.id) AS c FROM destination d "
                            + "JOIN article a ON a.destination_id = d.id AND a.status = 2 AND a.deleted = 0 "
                            + "WHERE d.deleted = 0 GROUP BY d.id",
                    rs -> { Map<Long, Long> m = new HashMap<>(); while (rs.next()) { m.put(rs.getLong(1), rs.getLong(2)); } return m; });
            Map<Long, Long> expectedTagCounts = jdbc.query("SELECT tg.id, COUNT(atg.article_id) AS c FROM tag tg "
                            + "JOIN article_tag atg ON atg.tag_id = tg.id "
                            + "JOIN article a ON a.id = atg.article_id AND a.status = 2 AND a.deleted = 0 "
                            + "WHERE tg.deleted = 0 GROUP BY tg.id",
                    rs -> { Map<Long, Long> m = new HashMap<>(); while (rs.next()) { m.put(rs.getLong(1), rs.getLong(2)); } return m; });

            // 预校验预期构造符合设计：tag11 = 2 篇公开（a10 + dstDeleted 下 1 篇）会插入 1 篇档之前 → 改为断言显式关键点 + 全序精确
            JsonNode overview = okData(OVERVIEW, admin);
            for (int days : new int[] {7, 30}) {
                long beforeRows = jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class);
                JsonNode data = okData(CHARTS + "?days=" + days, admin);
                assertChartsNonNull(data);
                assertFieldSet(data, CHARTS_FIELDS);

                JsonNode trend = data.path("trend");
                assertTrendConsecutiveDays(trend, days);
                for (int i = 0; i < days; i++) {
                    LocalDate day = today.minusDays(days - 1L - i);
                    assertThat(trend.get(i).path("userCount").asLong()).as("userCount " + day)
                            .isEqualTo(expectedUsers.getOrDefault(day, 0L));
                    assertThat(trend.get(i).path("articleCount").asLong()).as("articleCount " + day)
                            .isEqualTo(expectedArticles.getOrDefault(day, 0L));
                }
                assertThat(trend.get(days - 1).path("userCount").asLong())
                        .isEqualTo(overview.path("todayUserCount").asLong());
                assertThat(trend.get(days - 1).path("articleCount").asLong())
                        .isEqualTo(overview.path("todayArticleCount").asLong());
                assertThat(overview.path("todayUserCount").asLong()).isEqualTo(2L);
                // 今日未删攻略：dstA 2 + dstB 1 + dstD 四非公开态 4 + dstZero 草稿 1 = 8（已删 2 篇排除）
                assertThat(overview.path("todayArticleCount").asLong()).isEqualTo(8L);

                assertThat(trend.get(days - 1 - 3).path("userCount").asLong()).isZero();
                assertThat(trend.get(days - 1 - 3).path("articleCount").asLong()).isZero();
                assertThat(trend.get(days - 1 - 5).path("userCount").asLong()).isZero();
                assertThat(trend.get(days - 1 - 5).path("articleCount").asLong()).isZero();

                if (days == 7) {
                    assertThat(trend.get(0).path("date").asText()).isEqualTo(today.minusDays(6).toString());
                } else {
                    assertThat(trend.get(days - 1 - 8).path("userCount").asLong()).isEqualTo(1L);
                }

                JsonNode dist = data.path("articleStatusDistribution");
                long sum = 0;
                for (int s = 0; s < 5; s++) {
                    assertThat(dist.get(s).path("status").asInt()).isEqualTo(s);
                    assertThat(dist.get(s).path("label").asText()).isEqualTo(STATUS_LABELS[s]);
                    assertThat(dist.get(s).path("count").asLong()).isEqualTo(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM article WHERE deleted = 0 AND status = ?", Long.class, s));
                    sum += dist.get(s).path("count").asLong();
                }
                assertThat(sum).isEqualTo(overview.path("articleCount").asLong());

                assertRank(data.path("destinationRank"), expectedOrder(expectedDstCounts, 8),
                        dstNames, expectedDstCounts);
                assertRank(data.path("tagRank"), expectedOrder(expectedTagCounts, 10),
                        tagNames, expectedTagCounts);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(beforeRows);
            }

            // 显式手算核对目的地榜顺序与 TOP10 标签截断（dstA=4, dstB=4 同值 id ASC；dstC=3；dstD=1）
            JsonNode dstRank = okData(CHARTS + "?days=7", admin).path("destinationRank");
            List<Long> dstIds = idsOf(dstRank);
            assertThat(dstIds).containsExactly(dstA, dstB, dstC, dstD);
            assertThat(dstRank.get(0).path("articleCount").asLong()).isEqualTo(4L);
            assertThat(dstRank.get(1).path("articleCount").asLong()).isEqualTo(4L);
            assertThat(dstRank.get(2).path("articleCount").asLong()).isEqualTo(3L);
            assertThat(dstRank.get(3).path("articleCount").asLong()).isEqualTo(1L);

            JsonNode tagRank = okData(CHARTS + "?days=7", admin).path("tagRank");
            assertThat(tagRank.size()).isEqualTo(10);
            List<Long> tagIds = idsOf(tagRank);
            // tag0(3) → tag1(3)：同值 id ASC，tag0 在前
            assertThat(tagIds.subList(0, 2)).containsExactly(tags[0], tags[1]);
            assertThat(tagIds).doesNotContain(tagDeleted);
        } finally {
            jdbc.update("UPDATE `user` SET create_time = ? WHERE username = ?", originalAdminCreate,
                    ADMIN_USERNAME);
        }
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private Map<LocalDate, Long> loadDailyExpected(String table) {
        String sql = "SELECT DATE(create_time) AS d, COUNT(*) AS c FROM " + ("user".equals(table) ? "`user`" : "article")
                + " WHERE deleted = 0 GROUP BY DATE(create_time)";
        return jdbc.query(sql, rs -> {
            Map<LocalDate, Long> m = new HashMap<>();
            while (rs.next()) {
                m.put(rs.getDate("d").toLocalDate(), rs.getLong("c"));
            }
            return m;
        });
    }

    private long insertDst(Map<Long, String> names, String name, int deleted) {
        long id = insertDestination(name, 0, deleted);
        names.put(id, name);
        return id;
    }

    private void linkTags(long articleId, long... tagIds) {
        for (long tagId : tagIds) {
            linkTag(articleId, tagId);
        }
    }

    private void registerUserAt(String username, LocalDateTime createTime, int status, int deleted)
            throws Exception {
        registerAndLogin(username, "123456");
        long id = userIdOf(username);
        jdbc.update("UPDATE `user` SET create_time = ?, status = ?, deleted = ? WHERE id = ?",
                Timestamp.valueOf(createTime), status, deleted, id);
    }

    private long addArticle(long uid, Long destinationId, int status, int deleted, LocalDateTime time) {
        long id = insertArticle(uid, destinationId, "图表攻略-" + (++seq), "正文", status, deleted);
        jdbc.update("UPDATE article SET create_time = ?, update_time = ? WHERE id = ?",
                Timestamp.valueOf(time), Timestamp.valueOf(time), id);
        return id;
    }

    private int seq;

    private List<Long> expectedOrder(Map<Long, Long> counts, int limit) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<Long> idsOf(JsonNode array) {
        List<Long> ids = new java.util.ArrayList<>();
        for (JsonNode row : array) {
            ids.add(row.path("id").asLong());
        }
        return ids;
    }

    private void assertRank(JsonNode actual, List<Long> expectedIds, Map<Long, String> names,
            Map<Long, Long> expectedCounts) {
        assertThat(actual.isArray()).isTrue();
        assertThat(actual.size()).isEqualTo(expectedIds.size());
        for (int i = 0; i < expectedIds.size(); i++) {
            long id = expectedIds.get(i);
            assertFieldSet(actual.get(i), new HashSet<>(Arrays.asList("id", "name", "articleCount")));
            assertThat(actual.get(i).path("id").asLong()).isEqualTo(id);
            assertThat(actual.get(i).path("name").asText()).isEqualTo(names.get(id));
            assertThat(actual.get(i).path("articleCount").asLong()).isEqualTo(expectedCounts.get(id));
        }
    }

    private void assertTrendConsecutiveDays(JsonNode trend, int days) {
        assertThat(trend.isArray()).isTrue();
        assertThat(trend.size()).isEqualTo(days);
        LocalDate today = LocalDate.now();
        for (int i = 0; i < days; i++) {
            JsonNode point = trend.get(i);
            assertThat(point.path("date").isTextual()).isTrue();
            assertThat(point.path("date").asText()).isEqualTo(today.minusDays(days - 1L - i).toString());
            assertThat(point.path("userCount").isNumber()).isTrue();
            assertThat(point.path("articleCount").isNumber()).isTrue();
        }
    }

    private void assertEmptyStatusDistribution(JsonNode dist) {
        assertThat(dist.isArray()).isTrue();
        assertThat(dist.size()).isEqualTo(5);
        for (int s = 0; s < 5; s++) {
            assertThat(dist.get(s).path("status").asInt()).isEqualTo(s);
            assertThat(dist.get(s).path("label").asText()).isEqualTo(STATUS_LABELS[s]);
            assertThat(dist.get(s).path("count").asLong()).isZero();
        }
    }

    private void assertChartsNonNull(JsonNode data) {
        assertThat(data.isObject()).isTrue();
        for (String field : CHARTS_FIELDS) {
            assertThat(data.has(field)).as(field).isTrue();
            assertThat(data.get(field).isNull()).as(field).isFalse();
            assertThat(data.get(field).isArray()).as(field).isTrue();
        }
        assertThat(data.toString()).doesNotContain(":null");
    }

    private JsonNode okData(String url, String token) throws Exception {
        ResponseEntity<String> resp = getWithToken(url, token);
        assertThat(resp.getStatusCodeValue()).as(String.valueOf(resp.getBody())).isEqualTo(200);
        JsonNode json = body(resp);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private void assertFieldSet(JsonNode node, Set<String> expected) {
        Set<String> actual = new HashSet<>();
        node.fieldNames().forEachRemaining(actual::add);
        assertThat(actual).isEqualTo(expected);
    }
}
