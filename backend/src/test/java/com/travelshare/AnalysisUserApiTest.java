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

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 04：分析页用户维度——注册趋势、状态分布与活跃用户 TOP10（FR-STATS-01）。
 *
 * <p>口径（GDD §7.1）：注册量按 user.create_time 日期分桶；状态分布 = 启用 / 禁用计数；
 * 活跃度 = 发布攻略数（未删除全状态）+ 点赞数 + 收藏数 + 评论数（剔除已逻辑删），
 * 合计 DESC、并列按 user_id ASC 破缺。
 *
 * <p>断言基准一律是 JdbcTemplate 直查库的真实聚合，沿用 02 定调的双口径写法。
 */
class AnalysisUserApiTest extends ArticleTestSupport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 造数用占位密文：直插用户不参与登录，复用种子管理员的 BCrypt 串即可。 */
    private static final String PLACEHOLDER_HASH =
            "$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW";

    // ------------------------------------------------------------- 注册量趋势

    @Test
    void registrationTrendBucketsEqualDirectDatabaseDailyCounts() throws Exception {
        long anchor = registerUser("user_trend_anchor");
        long oldFirst = registerUser("user_trend_old_a");
        long oldSecond = registerUser("user_trend_old_b");
        long recent = registerUser("user_trend_recent");
        long deleted = registerUser("user_trend_del");
        LocalDate today = LocalDate.now();

        // 同一天两名用户（验证同日累加）、窗口内另一天、窗口内已逻辑删用户（不得计入）。
        setCreateTime(oldFirst, today.minusDays(10).atTime(9, 0));
        setCreateTime(oldSecond, today.minusDays(10).atTime(11, 0));
        setCreateTime(recent, today.minusDays(1).atTime(9, 0));
        setCreateTime(deleted, today.minusDays(5).atTime(9, 0));
        jdbc.update("UPDATE user SET deleted = 1 WHERE id = ?", deleted);
        assertThat(anchor).isPositive();

        JsonNode data = trend("");
        JsonNode dates = data.path("dates");
        JsonNode userCounts = data.path("userCounts");
        assertThat(dates.size()).isEqualTo(30);
        assertThat(userCounts.size()).isEqualTo(dates.size());

        long sum = 0;
        for (int i = 0; i < dates.size(); i++) {
            String day = dates.get(i).asText();
            long expected = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM user WHERE deleted = 0 AND DATE(create_time) = ?",
                    Long.class, day);
            assertThat(userCounts.get(i).asLong())
                    .as("注册量第 %d 桶（%s）与 JDBC 直查一致", i, day)
                    .isEqualTo(expected);
            sum += userCounts.get(i).asLong();
        }

        LocalDateTime windowStart = today.minusDays(29).atStartOfDay();
        LocalDateTime windowEnd = today.plusDays(1).atStartOfDay();
        long expectedSum = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleted = 0"
                        + " AND create_time >= ? AND create_time < ?",
                Long.class, windowStart, windowEnd);
        assertThat(sum).isEqualTo(expectedSum);
        // 同一天两名用户的桶至少为 2（其余桶仍逐日对账）。
        LocalDate sameDay = today.minusDays(10);
        int index = indexOfDay(dates, sameDay.toString());
        assertThat(index).isNotNegative();
        assertThat(userCounts.get(index).asLong()).isGreaterThanOrEqualTo(2);
    }

    // ----------------------------------------------------------- 状态分布

    @Test
    void userStatusDistributionEqualsDirectDatabaseCounts() throws Exception {
        registerUser("user_status_on_a");
        registerUser("user_status_on_b");
        long disabled = registerUser("user_status_off");
        long deleted = registerUser("user_status_del");
        jdbc.update("UPDATE user SET status = 0 WHERE id = ?", disabled);
        jdbc.update("UPDATE user SET status = 0, deleted = 1 WHERE id = ?", deleted);

        JsonNode overview = data("/api/admin/analysis/overview", "");
        JsonNode users = overview.path("userStatusDistribution");

        long dbEnabled = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleted = 0 AND status = 1", Long.class);
        long dbDisabled = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleted = 0 AND status = 0", Long.class);
        assertThat(users.path("enabled").asLong()).isEqualTo(dbEnabled);
        assertThat(users.path("disabled").asLong()).isEqualTo(dbDisabled);

        long dbTotal = jdbc.queryForObject("SELECT COUNT(*) FROM user WHERE deleted = 0", Long.class);
        assertThat(users.path("enabled").asLong() + users.path("disabled").asLong())
                .as("启用 + 禁用 == 未删除用户总数")
                .isEqualTo(dbTotal);
        // 与看板用户总数同一口径：两个页面不互相矛盾。
        assertThat(dbTotal).isEqualTo(data("/api/admin/stats/overview", "")
                .path("userTotal").asLong());

        // 无任何行为的账号不属于「活跃用户」，榜单为空。
        assertThat(overview.path("activeUsers").size()).isZero();
    }

    // --------------------------------------------------------- 活跃用户 TOP10

    @Test
    void activeUsersRankByFourBehaviorTotalsWithIdTieBreak() throws Exception {
        long busy = registerUser("user_active_busy");
        long second = registerUser("user_active_second");
        long zero = registerUser("user_active_zero");
        long deletedUser = insertUser("user_active_del", 1, 1);

        // busy：2 篇未删除攻略（通过 + 草稿都计）+ 1 篇已删攻略（不计）= 2
        long busyApproved = insertArticle(busy, 1L, "active_busy_approved", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, todayNoon());
        insertArticle(busy, 1L, "active_busy_draft", "正文", "正文", null,
                3, 1000, DRAFT, null, 0, 0, 0, 0, 0, todayNoon());
        insertArticle(busy, 1L, "active_busy_deleted", "正文", "正文", null,
                3, 1000, APPROVED, null, 1, 0, 0, 0, 0, todayNoon());

        // second：1 篇未删除攻略 = 1
        long secondArticle = insertArticle(second, 1L, "active_second_approved", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, todayNoon());

        // busy：点赞 2 + 收藏 1 + 评论 1（另 1 条已逻辑删，不计）→ 活跃度 2 + 2 + 1 + 1 = 6
        like(busy, busyApproved);
        like(busy, secondArticle);
        collect(busy, busyApproved);
        comment(busyApproved, busy, 0);
        comment(busyApproved, busy, 1);

        // second：点赞 1 + 收藏 1 + 评论 0 → 活跃度 1 + 1 + 1 = 3
        like(second, busyApproved);
        collect(second, busyApproved);

        // 已逻辑删用户即使行为更多也不进榜；零行为账号同样不进榜。
        insertArticle(deletedUser, 1L, "active_deleted_article", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, todayNoon());
        like(deletedUser, busyApproved);
        collect(deletedUser, busyApproved);
        comment(busyApproved, deletedUser, 0);

        // 12 个各只有 1 次点赞的并列用户：验证 limit=10 与 user_id ASC 破缺。
        List<Long> fillers = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            long filler = insertUser("user_active_f" + i, 1, 0);
            like(filler, busyApproved);
            fillers.add(filler);
        }

        JsonNode overview = data("/api/admin/analysis/overview", "");
        JsonNode activeUsers = overview.path("activeUsers");
        assertThat(activeUsers.size()).isEqualTo(10);

        List<Long> expectedIds = jdbc.queryForList(
                "SELECT t.userId FROM ("
                        + "  SELECT u.id AS userId,"
                        + "    (SELECT COUNT(*) FROM article a WHERE a.user_id = u.id AND a.deleted = 0)"
                        + "    + (SELECT COUNT(*) FROM like_record l WHERE l.user_id = u.id)"
                        + "    + (SELECT COUNT(*) FROM collect_record c WHERE c.user_id = u.id)"
                        + "    + (SELECT COUNT(*) FROM comment cm"
                        + "        WHERE cm.user_id = u.id AND cm.deleted = 0) AS total"
                        + "  FROM user u WHERE u.deleted = 0"
                        + ") t WHERE t.total > 0"
                        + " ORDER BY t.total DESC, t.userId ASC LIMIT 10",
                Long.class);
        assertThat(activeUserIds(activeUsers)).isEqualTo(expectedIds);
        assertThat(activeUserIds(activeUsers)).doesNotContain(zero, deletedUser);
        assertThat(activeUserIds(activeUsers)).contains(fillers.get(0), fillers.get(7));
        assertThat(activeUserIds(activeUsers)).doesNotContain(fillers.get(8));
        // 并列：busy（6）第一、second（3）第二，其余 1 分用户按 id 升序补满前十。
        assertThat(activeUserIds(activeUsers).get(0)).isEqualTo(busy);
        assertThat(activeUserIds(activeUsers).get(1)).isEqualTo(second);

        activeUsers.forEach(node -> {
            long userId = node.path("userId").asLong();
            Map<String, Object> dbUser = jdbc.queryForMap(
                    "SELECT nickname FROM user WHERE id = ?", userId);
            long expectedArticles = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE user_id = ? AND deleted = 0",
                    Long.class, userId);
            long expectedLikes = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM like_record WHERE user_id = ?", Long.class, userId);
            long expectedCollects = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM collect_record WHERE user_id = ?", Long.class, userId);
            long expectedComments = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM comment WHERE user_id = ? AND deleted = 0",
                    Long.class, userId);

            assertThat(node.path("nickname").asText()).isEqualTo(dbUser.get("nickname"));
            assertThat(node.path("articleCount").asLong()).isEqualTo(expectedArticles);
            assertThat(node.path("likeCount").asLong()).isEqualTo(expectedLikes);
            assertThat(node.path("collectCount").asLong()).isEqualTo(expectedCollects);
            assertThat(node.path("commentCount").asLong()).isEqualTo(expectedComments);
            assertThat(node.path("activityScore").asLong()).isEqualTo(
                    expectedArticles + expectedLikes + expectedCollects + expectedComments);
        });
    }

    // -------------------------------------------------------- 时间范围语义

    @Test
    void switchingRangeRefetchesUserTrendWhileSnapshotBlocksStayStable() throws Exception {
        LocalDate today = LocalDate.now();
        long oldUser = registerUser("user_range_old");
        long recentUser = registerUser("user_range_recent");
        setCreateTime(oldUser, today.minusDays(10).atTime(9, 0));
        setCreateTime(recentUser, today.minusDays(1).atTime(9, 0));

        JsonNode seven = trend("?range=7d");
        JsonNode thirty = trend("?range=30d");
        assertThat(seven.path("range").asText()).isEqualTo("7d");
        assertThat(thirty.path("range").asText()).isEqualTo("30d");
        assertThat(seven.path("dates").size()).isEqualTo(7);
        assertThat(thirty.path("dates").size()).isEqualTo(30);

        long sevenSum = countTotal(seven.path("userCounts"));
        long thirtySum = countTotal(thirty.path("userCounts"));
        assertThat(sevenSum).isEqualTo(jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleted = 0 AND create_time >= ?",
                Long.class, today.minusDays(6).atStartOfDay()));
        assertThat(thirtySum).isEqualTo(jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleted = 0 AND create_time >= ?",
                Long.class, today.minusDays(29).atStartOfDay()));
        // 近 7 天与近 30 天重新取数且结果不同：窗口外的注册量不进近 7 天。
        assertThat(thirtySum).isGreaterThan(sevenSum);

        // 状态分布与活跃用户是累计快照，不随范围变化（但每次切范围都重新取数）。
        JsonNode overviewSeven = data("/api/admin/analysis/overview", "?range=7d");
        JsonNode overviewThirty = data("/api/admin/analysis/overview", "?range=30d");
        assertThat(overviewSeven.path("userStatusDistribution"))
                .isEqualTo(overviewThirty.path("userStatusDistribution"));
        assertThat(overviewSeven.path("activeUsers")).isEqualTo(overviewThirty.path("activeUsers"));
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode trend(String query) throws Exception {
        return data("/api/admin/analysis/trend", query);
    }

    private JsonNode data(String path, String query) throws Exception {
        ResponseEntity<String> response = getWithToken(path + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private long insertUser(String username, int status, int deleted) {
        jdbc.update("INSERT INTO user (username, password, nickname, role, status, deleted)"
                        + " VALUES (?, ?, ?, 'USER', ?, ?)",
                username, PLACEHOLDER_HASH, username, status, deleted);
        return userIdOf(username);
    }

    private void setCreateTime(long userId, LocalDateTime createTime) {
        jdbc.update("UPDATE user SET create_time = ? WHERE id = ?",
                createTime.format(STAMP), userId);
    }

    private void like(long userId, long articleId) {
        jdbc.update("INSERT INTO like_record (user_id, article_id) VALUES (?, ?)", userId, articleId);
    }

    private void collect(long userId, long articleId) {
        jdbc.update("INSERT INTO collect_record (user_id, article_id) VALUES (?, ?)", userId, articleId);
    }

    private void comment(long articleId, long userId, int deleted) {
        jdbc.update("INSERT INTO comment (article_id, user_id, content, deleted, create_time)"
                        + " VALUES (?, ?, ?, ?, ?)",
                articleId, userId, "评论", deleted, todayNoon());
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

    private List<Long> activeUserIds(JsonNode activeUsers) {
        List<Long> ids = new ArrayList<>();
        activeUsers.forEach(node -> ids.add(node.path("userId").asLong()));
        return ids;
    }
}
