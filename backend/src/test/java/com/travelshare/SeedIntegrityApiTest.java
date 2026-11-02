package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 04「种子自洽重写」的恒等抽测（A4/A6 的种子口径）。
 *
 * <p>集成测试底座每个用例前会清空 article / 互动记录表 / 非 admin 用户，因此本类自己把
 * 与开发库同一份的 {@code db/seed.sql} 重新执行一遍，再从 HTTP 与 JDBC 两个口径观察。
 *
 * <p>三条不变量：
 * <ul>
 *   <li>计数列 = 记录行数：每篇前台可见攻略的 like_count / collect_count / comment_count
 *       恒等于对应记录行数（评论为未删行数）。</li>
 *   <li>非前台可见样本（草稿 / 待审 / 驳回 / 下架 / 已逻辑删）三计数列全 0，且三张记录表里没有任何行。</li>
 *   <li>排序名次不因重写漂移：sort=hot 的 id 序列固定，sort=latest 保留「同 create_time 时 id DESC」的破缺样本。</li>
 * </ul>
 *
 * <p>P1 数据分析（FR-STATS-01）追加两条时间口径不变量：
 * <ul>
 *   <li>种子攻略与三类互动记录的 create_time 全部落在「当前往前 30 天」窗口内，且分布在多个天；</li>
 *   <li>时间整体平移不改变相对先后与间隔——以 id 1 为参照的偏移逐秒等于改动前的硬编码值。</li>
 * </ul>
 *
 * <p>种子本身就是幂等脚本（INSERT IGNORE + comment 显式 id），这里额外重放两次验证行数不翻倍。
 */
class SeedIntegrityApiTest extends IntegrationTestBase {

    private static final String SEED_SCRIPT = "db/seed.sql";

    /** 前台可见攻略（id 1–12）与三计数列的约定值：{like, collect, comment}。 */
    private static final Map<Long, int[]> EXPECTED_COUNTS = new LinkedHashMap<>();

    static {
        EXPECTED_COUNTS.put(1L, new int[] {4, 2, 4});
        EXPECTED_COUNTS.put(2L, new int[] {3, 3, 3});
        EXPECTED_COUNTS.put(3L, new int[] {4, 2, 4});
        EXPECTED_COUNTS.put(4L, new int[] {5, 5, 5});
        EXPECTED_COUNTS.put(5L, new int[] {6, 6, 6});
        EXPECTED_COUNTS.put(6L, new int[] {2, 1, 1});
        EXPECTED_COUNTS.put(7L, new int[] {3, 2, 2});
        EXPECTED_COUNTS.put(8L, new int[] {1, 1, 1});
        EXPECTED_COUNTS.put(9L, new int[] {3, 3, 3});
        EXPECTED_COUNTS.put(10L, new int[] {1, 0, 0});
        EXPECTED_COUNTS.put(11L, new int[] {2, 2, 1});
        EXPECTED_COUNTS.put(12L, new int[] {0, 0, 0});
    }

    /** 最热名次：like+collect DESC、view DESC、id DESC（重写前后不漂移）。 */
    private static final List<Long> EXPECTED_HOT_ORDER = List.of(
            5L, 4L, 3L, 2L, 9L, 1L, 7L, 11L, 6L, 8L, 10L, 12L);

    /**
     * 以 id 1（原硬编码 2026-10-01 09:00）为参照，各篇 create_time 的偏移（秒）。
     *
     * <p>这组常量就是改动前的相对关系：动态平移后必须逐秒不变，
     * 否则最热名次样本与「最新」同刻破缺样本都会失去意义。
     */
    private static final Map<Long, Long> EXPECTED_ARTICLE_OFFSETS = new LinkedHashMap<>();

    static {
        EXPECTED_ARTICLE_OFFSETS.put(1L, 0L);
        EXPECTED_ARTICLE_OFFSETS.put(2L, 86400L);
        EXPECTED_ARTICLE_OFFSETS.put(3L, 172800L);
        EXPECTED_ARTICLE_OFFSETS.put(4L, 259200L);
        EXPECTED_ARTICLE_OFFSETS.put(5L, 345600L);
        EXPECTED_ARTICLE_OFFSETS.put(6L, 432000L);
        EXPECTED_ARTICLE_OFFSETS.put(7L, 518400L);
        EXPECTED_ARTICLE_OFFSETS.put(8L, 604800L);
        EXPECTED_ARTICLE_OFFSETS.put(9L, 691200L);
        EXPECTED_ARTICLE_OFFSETS.put(10L, 777600L);
        EXPECTED_ARTICLE_OFFSETS.put(11L, 777600L);
        EXPECTED_ARTICLE_OFFSETS.put(12L, 950400L);
        EXPECTED_ARTICLE_OFFSETS.put(13L, 954000L);
        EXPECTED_ARTICLE_OFFSETS.put(14L, 1036800L);
        EXPECTED_ARTICLE_OFFSETS.put(15L, 1040400L);
        EXPECTED_ARTICLE_OFFSETS.put(16L, 1123200L);
        EXPECTED_ARTICLE_OFFSETS.put(17L, -950400L);
    }

    @Autowired
    private DataSource dataSource;

    /**
     * 重放同一份种子脚本。
     *
     * <p>{@link EncodedResource} 显式指定 UTF-8：脚本文件是 UTF-8，而脚本里含中文，
     * 不指定时 Spring 会按平台默认字符集（中文 Windows 上是 GBK）读取，标题与评论会变乱码。
     */
    private void replaySeed() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new EncodedResource(new ClassPathResource(SEED_SCRIPT), StandardCharsets.UTF_8));
        }
    }

    // ------------------------------------------------- 断言 A：计数列 = 记录行数

    @Test
    void everyVisibleArticleCountEqualsItsRecordRows() throws Exception {
        replaySeed();

        List<Long> visibleIds = jdbc.queryForList(
                "SELECT id FROM article WHERE status = 2 AND deleted = 0 ORDER BY id", Long.class);
        assertThat(visibleIds).hasSizeGreaterThanOrEqualTo(12);

        for (Long id : visibleIds) {
            assertCountsMatchRecords(id);
            int[] expected = EXPECTED_COUNTS.get(id);
            if (expected != null) {
                assertThat(columnOf(id, "like_count")).isEqualTo(expected[0]);
                assertThat(columnOf(id, "collect_count")).isEqualTo(expected[1]);
                assertThat(columnOf(id, "comment_count")).isEqualTo(expected[2]);
            }
        }

        // 记录行只由 6 个种子旅行用户产生，且同一 (user, article) 不重复。
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM like_record l WHERE NOT EXISTS ("
                        + " SELECT 1 FROM user u WHERE u.id = l.user_id AND u.username IN ("
                        + seedUsernames() + "))", Integer.class)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM collect_record c WHERE NOT EXISTS ("
                        + " SELECT 1 FROM user u WHERE u.id = c.user_id AND u.username IN ("
                        + seedUsernames() + "))", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM like_record", Integer.class))
                .isEqualTo(jdbc.queryForObject(
                        "SELECT COUNT(DISTINCT user_id, article_id) FROM like_record", Integer.class));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM collect_record", Integer.class))
                .isEqualTo(jdbc.queryForObject(
                        "SELECT COUNT(DISTINCT user_id, article_id) FROM collect_record", Integer.class));

        // 评论：P0 只有一级评论（parent_id 全空），且全部未删。
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM comment WHERE parent_id IS NOT NULL OR deleted <> 0",
                Integer.class)).isZero();
    }

    @Test
    void seedTravelerUsersAreExactlySix() throws Exception {
        replaySeed();

        int travelers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE role = 'USER' AND status = 1 AND deleted = 0"
                        + " AND username IN (" + seedUsernames() + ")", Integer.class);
        assertThat(travelers).isEqualTo(6);
    }

    // -------------------------------------------------- 断言 B：非可见样本零互动

    @Test
    void nonVisibleSampleArticlesCarryNoInteraction() throws Exception {
        replaySeed();

        List<Long> hiddenIds = jdbc.queryForList(
                "SELECT id FROM article WHERE NOT (status = 2 AND deleted = 0) ORDER BY id", Long.class);
        assertThat(hiddenIds).isNotEmpty();

        for (Long id : hiddenIds) {
            assertThat(columnOf(id, "like_count")).isZero();
            assertThat(columnOf(id, "collect_count")).isZero();
            assertThat(columnOf(id, "comment_count")).isZero();
            assertThat(recordRowsOf(id, "like_record")).isZero();
            assertThat(recordRowsOf(id, "collect_record")).isZero();
            assertThat(recordRowsOf(id, "comment")).isZero();
        }
    }

    // ------------------------------------------- 断言 C：HTTP 观察排序名次不漂移

    @Test
    void hotAndLatestKeepTheirDocumentedOrder() throws Exception {
        replaySeed();

        List<Long> hotIds = ids(page("sort=hot&pageSize=50"));
        assertThat(hotIds).hasSizeGreaterThanOrEqualTo(12);
        assertThat(hotIds.subList(0, 12)).containsExactlyElementsOf(EXPECTED_HOT_ORDER);

        // 「最新」= create_time DESC, id DESC；id 10 与 11 同 create_time，先出现的是 11。
        List<Long> latestIds = ids(page("sort=latest&pageSize=50"));
        assertThat(latestIds).contains(10L, 11L);
        assertThat(latestIds.indexOf(11L)).isLessThan(latestIds.indexOf(10L));
    }

    // ----------------------------- 断言 D：HTTP 计数与 JDBC 记录行数双口径一致

    @Test
    void hotPageCountsMatchJdbcRecordRows() throws Exception {
        replaySeed();

        JsonNode records = page("sort=hot&pageSize=50").path("records");
        assertThat(records.size()).isGreaterThanOrEqualTo(12);
        for (JsonNode card : records) {
            long articleId = card.path("id").asLong();
            assertThat(card.path("likeCount").asInt())
                    .isEqualTo(recordRowsOf(articleId, "like_record"));
            assertThat(card.path("collectCount").asInt())
                    .isEqualTo(recordRowsOf(articleId, "collect_record"));
            assertThat(card.path("commentCount").asInt())
                    .isEqualTo(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM comment WHERE article_id = ? AND deleted = 0",
                            Integer.class, articleId));
        }
    }

    // ----------------------------- 断言 E：时间平移进近 30 天窗口，趋势图有形状

    @Test
    void seedTimesLandInRecentWindowWithTrendShape() throws Exception {
        replaySeed();

        // 攻略：全部落在「当前往前 30 天」窗口内（含边界），且分布在多个不同的天。
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE id BETWEEN 1 AND 17"
                        + " AND (create_time > NOW() OR create_time < DATE_SUB(NOW(), INTERVAL 30 DAY))",
                Integer.class)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(DISTINCT DATE(create_time)) FROM article WHERE id BETWEEN 1 AND 17",
                Integer.class)).isGreaterThanOrEqualTo(10);

        // 三类互动记录同样在窗口内，且各跨多个天（趋势折线不只有一根柱子）。
        for (String table : List.of("like_record", "collect_record", "comment")) {
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM " + table
                            + " WHERE create_time > NOW()"
                            + " OR create_time < DATE_SUB(NOW(), INTERVAL 30 DAY)",
                    Integer.class)).as("%s 越出近 30 天窗口", table).isZero();
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(DISTINCT DATE(create_time)) FROM " + table, Integer.class))
                    .as("%s 的天分布", table).isGreaterThanOrEqualTo(3);
        }
    }

    // ----------------------------- 断言 F：平移不改相对先后与间隔

    @Test
    void seedRelativeOrderAndIntervalsSurviveTheShift() throws Exception {
        replaySeed();

        for (Map.Entry<Long, Long> entry : EXPECTED_ARTICLE_OFFSETS.entrySet()) {
            assertThat(jdbc.queryForObject(
                    "SELECT TIMESTAMPDIFF(SECOND,"
                            + " (SELECT create_time FROM article WHERE id = 1), create_time)"
                            + " FROM article WHERE id = ?", Long.class, entry.getKey()))
                    .as("article %s 相对 id 1 的偏移", entry.getKey())
                    .isEqualTo(entry.getValue());
        }

        // 三张互动记录表内部「最早 → 最晚」的跨度与改动前一致。
        assertThat(spanSeconds("like_record")).isEqualTo(270000L);
        assertThat(spanSeconds("collect_record")).isEqualTo(194400L);
        assertThat(spanSeconds("comment")).isEqualTo(205200L);
    }

    private long spanSeconds(String table) {
        return jdbc.queryForObject(
                "SELECT TIMESTAMPDIFF(SECOND, MIN(create_time), MAX(create_time)) FROM " + table,
                Long.class);
    }

    // ------------------------------------------------------- 种子脚本幂等性

    @Test
    void replayingSeedTwiceDoesNotDuplicateRows() throws Exception {
        replaySeed();
        Map<String, Integer> before = snapshotTotals();

        replaySeed();
        Map<String, Integer> after = snapshotTotals();

        assertThat(after).isEqualTo(before);
        // 重放后计数列仍是记录行数（INSERT IGNORE 不改既有行，末尾的收敛 UPDATE 重算同一份值）。
        for (Long id : EXPECTED_COUNTS.keySet()) {
            assertCountsMatchRecords(id);
        }
    }

    // ------------------------------------------------------- 轮播种子（H1）

    /**
     * 种子轮播：2–3 条启用项、覆盖 ARTICLE / DESTINATION 两种 target_type、
     * img_url 留空走占位图，目标全部指向仍存在且未删的种子对象。
     */
    @Test
    void seedCarouselCoversBothTargetTypesWithPlaceholderImages() throws Exception {
        replaySeed();

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, img_url, target_type, target_id, sort, status, deleted"
                        + " FROM carousel ORDER BY sort ASC, id ASC");
        assertThat(rows.size()).isBetween(2, 3);

        assertThat(rows).extracting(row -> row.get("target_type"))
                .contains("ARTICLE", "DESTINATION");
        for (Map<String, Object> row : rows) {
            assertThat(row.get("img_url")).isNull();
            assertThat(((Number) row.get("status")).intValue()).isEqualTo(1);
            assertThat(((Number) row.get("deleted")).intValue()).isZero();

            long targetId = ((Number) row.get("target_id")).longValue();
            String table = "ARTICLE".equals(row.get("target_type")) ? "article" : "destination";
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM " + table + " WHERE id = ? AND deleted = 0",
                    Integer.class, targetId)).isEqualTo(1);
        }
    }

    // ---------------------------------------------------------------- 工具

    private void assertCountsMatchRecords(long articleId) throws Exception {
        assertThat(columnOf(articleId, "like_count"))
                .isEqualTo(recordRowsOf(articleId, "like_record"));
        assertThat(columnOf(articleId, "collect_count"))
                .isEqualTo(recordRowsOf(articleId, "collect_record"));
        assertThat(columnOf(articleId, "comment_count"))
                .isEqualTo(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM comment WHERE article_id = ? AND deleted = 0",
                        Integer.class, articleId));
    }

    private int columnOf(long articleId, String column) {
        return jdbc.queryForObject("SELECT " + column + " FROM article WHERE id = ?",
                Integer.class, articleId);
    }

    private int recordRowsOf(long articleId, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE article_id = ?",
                Integer.class, articleId);
    }

    private Map<String, Integer> snapshotTotals() {
        Map<String, Integer> totals = new LinkedHashMap<>();
        totals.put("article", jdbc.queryForObject("SELECT COUNT(*) FROM article", Integer.class));
        totals.put("like", jdbc.queryForObject("SELECT COUNT(*) FROM like_record", Integer.class));
        totals.put("collect", jdbc.queryForObject("SELECT COUNT(*) FROM collect_record", Integer.class));
        totals.put("comment", jdbc.queryForObject("SELECT COUNT(*) FROM comment", Integer.class));
        totals.put("carousel", jdbc.queryForObject("SELECT COUNT(*) FROM carousel", Integer.class));
        return totals;
    }

    /** 6 个种子旅行用户的 username 字面量（IN 列表），避免写死数字 id。 */
    private String seedUsernames() {
        return "'traveler_xiaohai', 'traveler_shanye', 'traveler_alan',"
                + " 'traveler_mumu', 'traveler_jiangyu', 'traveler_qingfeng'";
    }

    private JsonNode page(String query) throws Exception {
        URI uri = UriComponentsBuilder.fromPath("/api/article/page")
                .query(query).build().encode().toUri();
        ResponseEntity<String> response = rest.exchange(uri, HttpMethod.GET,
                new HttpEntity<>(new HttpHeaders()), String.class);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private List<Long> ids(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }
}
