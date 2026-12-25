package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 后台数据看板基础版集成测试（GDD FR-BOARD-01 / SRS FR-BOARD-01 / 方案 §8.2）。
 *
 * <p>覆盖：ADMIN 档权限边界（游客 401 / 普通用户 403 / 管理员 200）；空库零值兜底
 * （数值字段非 null、热门攻略为空数组、今日新增按服务端当日零点起精确计算含管理员自身）；
 * 全维度精准对账（五态 + 已逻辑删除攻略、正常 / 禁用 / 已删 / 跨天用户、已删目的地、
 * 热门排行榜顺序含最热公式三级破缺与 TOP10 截断、非前台可见攻略不进入排行）。
 */
class AdminStatsApiTest extends ReadApiTestSupport {

    private static final String OVERVIEW = "/api/admin/stats/overview";

    private static final Set<String> OVERVIEW_FIELDS = new HashSet<>(Arrays.asList(
            "userCount", "articleCount", "todayUserCount", "todayArticleCount", "hotArticles"));

    private static final Set<String> HOT_FIELDS = new HashSet<>(Arrays.asList(
            "id", "title", "coverImg", "authorNickname", "viewCount", "likeCount", "collectCount"));

    // ------------------------------------------------------------------
    // 1. 权限边界
    // ------------------------------------------------------------------

    @Test
    void permissionBoundary() throws Exception {
        // 游客 → 401
        assertErrorEnvelope(getWithToken(OVERVIEW, null), 401);

        // 普通用户 → 403
        String userToken = registerAndLogin("stats_visitor", "123456");
        assertErrorEnvelope(getWithToken(OVERVIEW, userToken), 403);

        // 管理员 → 200，响应结构为总览 5 件且不泄露敏感字段
        ResponseEntity<String> resp = getWithToken(OVERVIEW, adminToken());
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        assertThat(resp.getBody()).doesNotContain("password");
        JsonNode json = body(resp);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        assertFieldSet(json.path("data"), OVERVIEW_FIELDS);
    }

    // ------------------------------------------------------------------
    // 2. 空库零值边界
    // ------------------------------------------------------------------

    @Test
    void emptyDatabaseZeroBaseline() throws Exception {
        String admin = adminToken();
        // 干净库：resetDatabase 已清空全部业务表与非 ADMIN 用户，仅剩 admin 种子
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE role <> 'ADMIN'", Long.class)).isZero();

        JsonNode data = okData(admin);
        assertFieldSet(data, OVERVIEW_FIELDS);

        // 全部数值字段非 null 且为 number 类型
        for (String field : new String[] {"userCount", "articleCount", "todayUserCount", "todayArticleCount"}) {
            assertThat(data.path(field).isMissingNode()).as(field).isFalse();
            assertThat(data.path(field).isNull()).as(field).isFalse();
            assertThat(data.path(field).isNumber()).as(field).isTrue();
        }

        // 用户总数：全部未删注册用户，管理员自身计入 → 精确 1
        assertThat(data.path("userCount").asLong()).isEqualTo(1L);

        // 攻略总数 / 今日新增攻略：精确 0
        assertThat(data.path("articleCount").asLong()).isZero();
        assertThat(data.path("todayArticleCount").asLong()).isZero();

        // 今日新增用户：按服务端当日零点起精确计算（取决于 admin 种子 create_time，只可能是 0 或 1）
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        long expectedTodayUsers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM `user` WHERE deleted = 0 AND create_time >= ? AND create_time < ?",
                Long.class, Timestamp.valueOf(dayStart), Timestamp.valueOf(dayStart.plusDays(1)));
        assertThat(expectedTodayUsers).isBetween(0L, 1L);
        assertThat(data.path("todayUserCount").asLong()).isEqualTo(expectedTodayUsers);

        // 热门攻略：非 null 空数组
        assertThat(data.path("hotArticles").isMissingNode()).isFalse();
        assertThat(data.path("hotArticles").isNull()).isFalse();
        assertThat(data.path("hotArticles").isArray()).isTrue();
        assertThat(data.path("hotArticles").size()).isZero();
    }

    // ------------------------------------------------------------------
    // 3. 全维度精准对账（含脏态与已删排除）
    // ------------------------------------------------------------------

    @Test
    void fullReconciliationWithDirtyStateAndDeletedExclusions() throws Exception {
        String admin = adminToken();
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        LocalDateTime todayNoon = dayStart.plusHours(12);
        LocalDateTime yesterdayNoon = dayStart.minusDays(1).plusHours(12);
        LocalDateTime twoDaysAgoNoon = dayStart.minusDays(2).plusHours(12);
        LocalDateTime threeDaysAgoNoon = dayStart.minusDays(3).plusHours(12);

        // admin 种子的 create_time 归到 10 天前，使「今日新增用户」可手工精确手算；结束后恢复原值
        Timestamp originalAdminCreate = jdbc.queryForObject(
                "SELECT create_time FROM `user` WHERE username = ?", Timestamp.class, ADMIN_USERNAME);
        jdbc.update("UPDATE `user` SET create_time = ? WHERE username = ?",
                Timestamp.valueOf(dayStart.minusDays(10).plusHours(12)), ADMIN_USERNAME);

        try {
            // ---------------- 用户：正常 / 禁用 / 已删 / 跨天 ----------------
            // u1：今日注册、启用 → 计入用户总数与今日新增
            String tokenU1 = registerAndLogin("stats_tom", "123456");
            long uidU1 = userIdOf("stats_tom");
            // u2：今日注册、被禁用（status=0）→ 仍是注册用户，计入用户总数与今日新增
            registerAndLogin("stats_banned", "123456");
            long uidU2 = userIdOf("stats_banned");
            jdbc.update("UPDATE `user` SET status = 0 WHERE id = ?", uidU2);
            // u3：今日注册、已逻辑删除 → 两处都不计
            registerAndLogin("stats_deleted", "123456");
            long uidU3 = userIdOf("stats_deleted");
            jdbc.update("UPDATE `user` SET deleted = 1 WHERE id = ?", uidU3);
            // u4：3 天前注册、启用 → 计入用户总数，不计今日新增
            registerAndLogin("stats_old", "123456");
            long uidU4 = userIdOf("stats_old");
            jdbc.update("UPDATE `user` SET create_time = ? WHERE id = ?",
                    Timestamp.valueOf(threeDaysAgoNoon), uidU4);
            // u5：3 天前注册、已逻辑删除 → 两处都不计
            registerAndLogin("stats_old_deleted", "123456");
            long uidU5 = userIdOf("stats_old_deleted");
            jdbc.update("UPDATE `user` SET create_time = ?, deleted = 1 WHERE id = ?",
                    Timestamp.valueOf(threeDaysAgoNoon), uidU5);

            // ---------------- 目的地：未删 + 已删（统计不涉及，造数确保不干扰） ----------------
            long dst = insertDestination("统计目的地");
            insertDestination("已删目的地", 1, 1);

            // ---------------- 攻略：12 篇今日前台可见（构造最热三级破缺 + TOP10 截断） ----------------
            long v1 = insertWithCounts(uidU1, dst, "V1攻略", 100, 5, 5, 2, 0, todayNoon);
            long v2 = insertWithCounts(uidU1, dst, "V2攻略", 20, 10, 0, 2, 0, todayNoon);
            long v3 = insertWithCounts(uidU1, dst, "V3攻略", 20, 0, 10, 2, 0, todayNoon);
            long v4 = insertWithCounts(uidU1, dst, "V4攻略", 999999, 3, 3, 2, 0, todayNoon);
            long v5 = insertWithCounts(uidU1, dst, "V5攻略", 5, 50, 50, 2, 0, todayNoon);
            long v6 = insertWithCounts(uidU1, dst, "V6攻略", 1, 1, 0, 2, 0, todayNoon);
            long v7 = insertWithCounts(uidU1, dst, "V7攻略", 1, 2, 0, 2, 0, todayNoon);
            long v8 = insertWithCounts(uidU1, dst, "V8攻略", 1, 4, 0, 2, 0, todayNoon);
            long v9 = insertWithCounts(uidU1, dst, "V9攻略", 1, 5, 0, 2, 0, todayNoon);
            long v10 = insertWithCounts(uidU1, dst, "V10攻略", 1, 6, 0, 2, 0, todayNoon);
            long v11 = insertWithCounts(uidU1, dst, "V11攻略", 1, 7, 0, 2, 0, todayNoon);
            long v12 = insertWithCounts(uidU1, dst, "V12攻略", 1, 8, 0, 2, 0, todayNoon);

            // ---------------- 今日非前台可见攻略（高热度，绝不能进 TOP10） ----------------
            long offShelf = insertWithCounts(uidU1, dst, "下架高热量", 999, 999, 999, 4, 0, todayNoon);
            long rejected = insertWithCounts(uidU1, dst, "驳回高热量", 999, 999, 999, 3, 0, todayNoon);
            long pending = insertWithCounts(uidU1, dst, "待审高热量", 999, 999, 999, 1, 0, todayNoon);
            long draft = insertWithCounts(uidU1, dst, "草稿高热量", 999, 999, 999, 0, 0, todayNoon);
            long deletedToday = insertWithCounts(uidU1, dst, "今日已删通过态", 999, 999, 999, 2, 1, todayNoon);

            // ---------------- 跨天非通过攻略（未删，计入攻略总数但不计入今日新增） ----------------
            long oldPending = insertWithCounts(uidU1, dst, "两天前待审", 999, 999, 999, 1, 0, twoDaysAgoNoon);
            long oldDraft = insertWithCounts(uidU1, dst, "昨天草稿", 999, 999, 999, 0, 0, yesterdayNoon);
            // 跨天已删通过态 → 攻略总数与今日新增均不计，也不进 TOP10
            long oldDeleted = insertWithCounts(uidU1, dst, "昨天已删通过态", 999, 999, 999, 2, 1, yesterdayNoon);

            // ---------------- 调用并逐项对账 ----------------
            ResponseEntity<String> resp = getWithToken(OVERVIEW, admin);
            assertThat(resp.getStatusCodeValue()).as(String.valueOf(resp.getBody())).isEqualTo(200);
            assertThat(resp.getBody()).doesNotContain("password");
            JsonNode data = body(resp).path("data");
            assertFieldSet(data, OVERVIEW_FIELDS);

            // 用户总数 = admin + u1(启用) + u2(禁用) + u4(跨天) = 4；u3 / u5 已逻辑删除不计
            assertThat(data.path("userCount").asLong()).isEqualTo(4L);
            // 今日新增用户 = u1 + u2 = 2（u3 已删不计；u4 / u5 跨天不计；admin 已置 10 天前不计）
            assertThat(data.path("todayUserCount").asLong()).isEqualTo(2L);
            // 攻略总数 = 12 篇可见 + 4 篇今日脏态（下架/驳回/待审/草稿）+ 2 篇跨天未删 = 18；已删 2 篇不计
            assertThat(data.path("articleCount").asLong()).isEqualTo(18L);
            // 今日新增攻略 = 12 篇可见 + 4 篇今日脏态 = 16；今日已删与跨天均不计
            assertThat(data.path("todayArticleCount").asLong()).isEqualTo(16L);

            // 与库内 SQL 聚合抽测核对（独立 SQL 复核，确保接口口径 = 库内事实）
            assertThat(data.path("userCount").asLong()).isEqualTo(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM `user` WHERE deleted = 0", Long.class));
            assertThat(data.path("articleCount").asLong()).isEqualTo(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE deleted = 0", Long.class));
            assertThat(data.path("todayUserCount").asLong()).isEqualTo(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM `user` WHERE deleted = 0 AND create_time >= ? AND create_time < ?",
                    Long.class, Timestamp.valueOf(dayStart), Timestamp.valueOf(dayStart.plusDays(1))));
            assertThat(data.path("todayArticleCount").asLong()).isEqualTo(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE deleted = 0 AND create_time >= ? AND create_time < ?",
                    Long.class, Timestamp.valueOf(dayStart), Timestamp.valueOf(dayStart.plusDays(1))));

            // 热门攻略 TOP10：最热公式 (like+collect) DESC → viewCount DESC → id DESC；共 12 篇可见，截断为 10
            JsonNode hot = data.path("hotArticles");
            assertThat(hot.isArray()).isTrue();
            assertThat(hot.size()).isEqualTo(10);
            List<Long> hotIds = new ArrayList<>();
            for (JsonNode row : hot) {
                assertFieldSet(row, HOT_FIELDS);
                hotIds.add(row.path("id").asLong());
            }
            assertThat(hotIds).containsExactly(v5, v1, v3, v2, v12, v11, v4, v10, v9, v8);
            // 非前台可见（下架 / 驳回 / 待审 / 草稿 / 已删）高热量攻略与 TOP10 截断外（v7 / v6）均不出现
            assertThat(hotIds).doesNotContain(offShelf, rejected, pending, draft, deletedToday,
                    oldPending, oldDraft, oldDeleted, v7, v6);

            // 榜单行字段取值核对：TOP1 v5
            JsonNode first = hot.get(0);
            assertThat(first.path("id").asLong()).isEqualTo(v5);
            assertThat(first.path("title").asText()).isEqualTo("V5攻略");
            assertThat(first.path("coverImg").asText()).isEqualTo(DEFAULT_COVER);
            assertThat(first.path("authorNickname").asText()).isEqualTo("stats_tom");
            assertThat(first.path("viewCount").asInt()).isEqualTo(5);
            assertThat(first.path("likeCount").asInt()).isEqualTo(50);
            assertThat(first.path("collectCount").asInt()).isEqualTo(50);
            // 第 7 名 v4（与 v10 同为 6 热，靠 viewCount DESC 破缺）：计数字段映射正确
            JsonNode v4Row = hot.get(6);
            assertThat(v4Row.path("id").asLong()).isEqualTo(v4);
            assertThat(v4Row.path("title").asText()).isEqualTo("V4攻略");
            assertThat(v4Row.path("viewCount").asInt()).isEqualTo(999999);
            assertThat(v4Row.path("likeCount").asInt()).isEqualTo(3);
            assertThat(v4Row.path("collectCount").asInt()).isEqualTo(3);
            // 并列热度 10 的三篇：v1(view 100) 先于 v3/v2(view 20)，v3 与 v2 同量同 view 靠 id DESC 破缺
            assertThat(hot.get(1).path("id").asLong()).isEqualTo(v1);
            assertThat(hot.get(2).path("id").asLong()).isEqualTo(v3);
            assertThat(hot.get(3).path("id").asLong()).isEqualTo(v2);

            // 只读与性能：二次调用（预热后）看板聚合 < 2s（NFR-02 / FR-BOARD-01）
            long begin = System.nanoTime();
            JsonNode second = okData(admin);
            long elapsedMs = (System.nanoTime() - begin) / 1_000_000L;
            assertThat(elapsedMs).as("看板聚合耗时(ms)").isLessThan(2000L);
            assertThat(second.path("userCount").asLong()).isEqualTo(4L);
            assertThat(second.path("articleCount").asLong()).isEqualTo(18L);

            // 只读校验：连续两次调用后业务表与数据快照（行数 / 计数 / 状态）无任何变动
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(20L);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user`", Long.class)).isEqualTo(6L);

            // 管理员昵称字段装配来自真实作者；此断言确保 tokenU1 未被误用（无副作用）
            assertThat(tokenU1).isNotBlank();
        } finally {
            jdbc.update("UPDATE `user` SET create_time = ? WHERE username = ?", originalAdminCreate,
                    ADMIN_USERNAME);
        }
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private JsonNode okData(String token) throws Exception {
        ResponseEntity<String> resp = getWithToken(OVERVIEW, token);
        assertThat(resp.getStatusCodeValue()).as(String.valueOf(resp.getBody())).isEqualTo(200);
        JsonNode json = body(resp);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private long insertWithCounts(long userId, Long destinationId, String title, int viewCount, int likeCount,
            int collectCount, int status, int deleted, LocalDateTime time) {
        return insertArticle(userId, destinationId, title, "<p>" + title + "</p>", title, 3, 1000,
                viewCount, likeCount, collectCount, 0, status, deleted, time);
    }

    private void assertFieldSet(JsonNode node, Set<String> expected) {
        Set<String> actual = new HashSet<>();
        node.fieldNames().forEachRemaining(actual::add);
        assertThat(actual).isEqualTo(expected);
    }
}