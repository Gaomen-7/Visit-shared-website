package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelshare.common.HtmlSanitizer;

/**
 * T8 验收级种子脚本 {@code db/seed.sql} 真库校验（开发 / 答辩演示同一份文件）。
 *
 * <p>每个用例开始前：删表引导数据后，在真实测试库 {@code travel_share_test} 上完整执行 seed.sql；
 * 用例结束后：彻底清空 9 张业务表并回填 admin 引导账号（id=1），保证不污染其它 118 条集成测试。
 *
 * <p>覆盖：9 表非零造数 + 五态齐全；逐篇计数恒等式零偏差；content 已白名单净化且
 * content_text = extractPlainText(content)；明文账号可真实登录、禁用账号被拒；首页四区块 + 攻略分页 +
 * 后台看板端到端冒烟，条数与顺序与库内事实逐一吻合。
 */
class SeedSqlValidationTest extends IntegrationTestBase {

    private static final String SEED_SCRIPT = "db/seed.sql";

    private static final String ADMIN_INSERT = "INSERT INTO `user` (id, username, password, nickname, intro, role, "
            + "status, deleted) VALUES (1, 'admin', "
            + "'$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW', "
            + "'管理员', '系统预置管理员账号', 'ADMIN', 1, 0)";

    @BeforeEach
    void loadSeedScript() throws Exception {
        DataSource dataSource = jdbc.getDataSource();
        assertThat(dataSource).isNotNull();
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new EncodedResource(new ClassPathResource(SEED_SCRIPT), StandardCharsets.UTF_8));
        }
    }

    @AfterEach
    void restoreCleanDatabase() {
        // 引用安全顺序清空 9 张业务表，并回填 admin 引导账号（与 bootstrap.sql 等价），还原干净底座
        jdbc.update("DELETE FROM article_tag");
        jdbc.update("DELETE FROM like_record");
        jdbc.update("DELETE FROM collect_record");
        jdbc.update("DELETE FROM comment");
        jdbc.update("DELETE FROM article");
        jdbc.update("DELETE FROM carousel");
        jdbc.update("DELETE FROM tag");
        jdbc.update("DELETE FROM destination");
        jdbc.update("DELETE FROM `user`");
        jdbc.update(ADMIN_INSERT);
    }

    // ------------------------------------------------------------------
    // 1. 导入零报错 + 9 表非零 + 五态齐全
    // ------------------------------------------------------------------

    @Test
    void seedLoadsCleanlyAcrossAllNineTablesAndCoversFiveStates() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String table : Arrays.asList("user", "destination", "tag", "article", "article_tag", "comment",
                "like_record", "collect_record", "carousel")) {
            String sql = "SELECT COUNT(*) FROM " + ("user".equals(table) ? "`user`" : table);
            counts.put(table, jdbc.queryForObject(sql, Long.class));
        }
        assertThat(counts).containsEntry("user", 7L)
                .containsEntry("destination", 8L)
                .containsEntry("tag", 10L)
                .containsEntry("article", 19L)
                .containsEntry("article_tag", 44L)
                .containsEntry("comment", 10L)
                .containsEntry("like_record", 47L)
                .containsEntry("collect_record", 43L)
                .containsEntry("carousel", 4L);

        // 用户构成：1 管理员 + 5 启用普通用户 + 1 禁用用户，全部 deleted=0
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM `user` WHERE role = 'ADMIN' AND status = 1 AND deleted = 0", Long.class))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM `user` WHERE role = 'USER' AND status = 1 AND deleted = 0", Long.class))
                .isEqualTo(5L);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM `user` WHERE role = 'USER' AND status = 0 AND deleted = 0", Long.class))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE deleted <> 0", Long.class)).isZero();

        // 五态覆盖：0:1 / 1:1 / 2:15 / 3:1 / 4:1；所有攻略均未逻辑删除
        Map<Integer, Long> byStatus = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) AS c FROM article GROUP BY status ORDER BY status",
                rs -> {
                    byStatus.put(rs.getInt("status"), rs.getLong("c"));
                });
        assertThat(byStatus).containsEntry(0, 1L)
                .containsEntry(1, 1L)
                .containsEntry(2, 15L)
                .containsEntry(3, 1L)
                .containsEntry(4, 1L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article WHERE deleted <> 0", Long.class)).isZero();

        // 驳回 / 下架需带合理原因；草稿 / 待审没有原因
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE status IN (3, 4) AND (reject_reason IS NULL OR reject_reason = '')",
                Long.class)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE status IN (0, 1, 2) AND reject_reason IS NOT NULL", Long.class))
                .isZero();

        // 评论全部是一级评论、未删
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE parent_id IS NOT NULL", Long.class))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE deleted <> 0", Long.class)).isZero();

        // 标签关联：无重复、全部指向存在的攻略与标签
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT article_id, tag_id FROM article_tag "
                + "GROUP BY article_id, tag_id HAVING COUNT(*) > 1) t", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article_tag at LEFT JOIN article a ON a.id = at.article_id "
                + "LEFT JOIN tag t ON t.id = at.tag_id WHERE a.id IS NULL OR t.id IS NULL", Long.class)).isZero();
        // 每篇 APPROVED 攻略关联 1–3 个去重标签
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article a WHERE a.status = 2 AND a.deleted = 0 AND "
                + "(SELECT COUNT(*) FROM article_tag at WHERE at.article_id = a.id) NOT BETWEEN 1 AND 3", Long.class))
                .isZero();

        // 攻略的 destination_id / user_id 全部有效，目的地与标签全部未删
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article a LEFT JOIN destination d ON d.id = a.destination_id "
                + "LEFT JOIN `user` u ON u.id = a.user_id WHERE d.id IS NULL OR u.id IS NULL", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM destination WHERE deleted <> 0", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tag WHERE deleted <> 0", Long.class)).isZero();

        // 轮播：启用 3 条 + 停用 1 条；目标类型合法且目标真实存在（ARTICLE 须为未删 APPROVED）
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel WHERE status = 1 AND deleted = 0", Long.class))
                .isEqualTo(3L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel WHERE status = 0 AND deleted = 0", Long.class))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel WHERE target_type NOT IN ('ARTICLE', 'DESTINATION')",
                Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel c WHERE c.target_type = 'ARTICLE' AND NOT EXISTS "
                + "(SELECT 1 FROM article a WHERE a.id = c.target_id AND a.status = 2 AND a.deleted = 0)", Long.class))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel c WHERE c.target_type = 'DESTINATION' AND NOT EXISTS "
                + "(SELECT 1 FROM destination d WHERE d.id = c.target_id AND d.deleted = 0)", Long.class)).isZero();
    }

    // ------------------------------------------------------------------
    // 2. 计数恒等式零偏差 + 富文本 / 纯文本一致性
    // ------------------------------------------------------------------

    @Test
    void countIdentitiesHaveZeroDeviationAndContentTextMatchesSanitizedHtml() {
        // 恒等式：like_count / collect_count / comment_count（deleted=0）逐篇零偏差
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article a WHERE a.like_count <> "
                + "(SELECT COUNT(*) FROM like_record l WHERE l.article_id = a.id)", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article a WHERE a.collect_count <> "
                + "(SELECT COUNT(*) FROM collect_record c WHERE c.article_id = a.id)", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article a WHERE a.comment_count <> "
                + "(SELECT COUNT(*) FROM comment c WHERE c.article_id = a.id AND c.deleted = 0)", Long.class))
                .isZero();

        // 反过来：记录表不存在孤儿行 / 重复收藏点赞
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM like_record l LEFT JOIN article a ON a.id = l.article_id "
                + "WHERE a.id IS NULL", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM collect_record c LEFT JOIN article a ON a.id = c.article_id "
                + "WHERE a.id IS NULL", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment c LEFT JOIN article a ON a.id = c.article_id "
                + "WHERE a.id IS NULL", Long.class)).isZero();

        // 富文本净化 + 纯文本双写一致：19 篇逐篇比对
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id, content, content_text FROM article ORDER BY id");
        assertThat(rows).hasSize(19);
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            String content = (String) row.get("content");
            String contentText = (String) row.get("content_text");
            // Jsoup 输出块级标签间会带换行，归一化块间空白后应与库内 content 完全一致（等价于已过白名单）
            String sanitized = HtmlSanitizer.sanitize(content);
            assertThat(sanitized.replaceAll(">\\s+<", "><")).as("article %d content 已净化", id)
                    .isEqualTo(content);
            assertThat(HtmlSanitizer.extractPlainText(content)).as("article %d content_text 与正文一致", id)
                    .isEqualTo(contentText);
            assertThat(content).doesNotContainIgnoringCase("<script").doesNotContainIgnoringCase("onerror");
            assertThat(contentText).doesNotContain("<").doesNotContain(">");
        }
    }

    @Test
    void keywordSearchHitsPlainTextAndTitleOnlyNotHtmlTags() throws Exception {
        // 游客即可查攻略列表
        JsonNode sea = body(getWithToken("/api/article/page?keyword=" + encode("海鲜"), null)).path("data");
        // 「海鲜」在文章 1（正文）与文章 11（标题 + 正文）中出现，按最新排序：11 在前、1 在后
        assertThat(sea.path("total").asLong()).isEqualTo(2L);
        assertThat(idsOf(sea.path("records"))).containsExactly(11L, 1L);

        // HTML 标签名 / 属性词只在富文本里，绝不能命中任何攻略
        for (String tagWord : Arrays.asList("p", "div", "class", "strong")) {
            JsonNode none = body(getWithToken("/api/article/page?keyword=" + encode(tagWord), null)).path("data");
            assertThat(none.path("total").asLong()).as("关键词 %s 不应命中 HTML 标签", tagWord).isZero();
            assertThat(none.path("records")).isEmpty();
        }
    }

    // ------------------------------------------------------------------
    // 3. 明文账号真实登录 + 禁用账号被拒
    // ------------------------------------------------------------------

    @Test
    void seededPlaintextAccountsCanLoginAndBannedAccountIsRejected() throws Exception {
        // 管理员
        ResponseEntity<String> adminLogin = postJson("/api/auth/login",
                "{\"username\":\"admin\",\"password\":\"admin123\"}", null);
        assertThat(adminLogin.getStatusCodeValue()).isEqualTo(200);
        JsonNode adminData = body(adminLogin).path("data");
        assertThat(adminData.path("token").asText()).isNotBlank();
        assertThat(adminData.path("role").asText()).isEqualTo("ADMIN");
        String admin = adminData.path("token").asText();
        // 管理员 Token 可访问后台看板（ADMIN 档真实生效）
        assertThat(getWithToken("/api/admin/stats/overview", admin).getStatusCodeValue()).isEqualTo(200);

        // 普通启用用户：xiaohai / 123456
        ResponseEntity<String> userLogin = postJson("/api/auth/login",
                "{\"username\":\"xiaohai\",\"password\":\"123456\"}", null);
        assertThat(userLogin.getStatusCodeValue()).isEqualTo(200);
        String user = body(userLogin).path("data").path("token").asText();
        assertThat(user).isNotBlank();

        // 普通用户 Token 访问后台看板 → 403
        assertErrorEnvelope(getWithToken("/api/admin/stats/overview", user), 403);

        // 禁用账号：banned01 / 123456 → 400 且提示含「禁用」
        ResponseEntity<String> banned = postJson("/api/auth/login",
                "{\"username\":\"banned01\",\"password\":\"123456\"}", null);
        assertErrorEnvelope(banned, 400);
        assertThat(body(banned).path("message").asText()).contains("禁用");

        // 错误口令不可登录
        assertErrorEnvelope(postJson("/api/auth/login",
                "{\"username\":\"xiaohai\",\"password\":\"admin123\"}", null), 400);
    }

    // ------------------------------------------------------------------
    // 4. 首页 + 攻略分页 + 后台看板端到端冒烟（条数与顺序与库内事实一致）
    // ------------------------------------------------------------------

    @Test
    void homeEndpointsPaginationAndAdminOverviewMatchSeededDatabase() throws Exception {
        // 首页轮播：仅启用 3 条（停用 1 条不出现），sort ASC, id ASC
        ResponseEntity<String> carouselResp = getWithToken("/api/home/carousel", null);
        assertThat(carouselResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode carousel = body(carouselResp).path("data");
        assertThat(carousel).hasSize(3);
        assertThat(carousel.get(0).path("targetType").asText()).isEqualTo("ARTICLE");
        assertThat(carousel.get(0).path("targetId").asLong()).isEqualTo(1L);
        assertThat(carousel.get(1).path("targetType").asText()).isEqualTo("DESTINATION");
        assertThat(carousel.get(1).path("targetId").asLong()).isEqualTo(4L);
        assertThat(carousel.get(2).path("targetType").asText()).isEqualTo("ARTICLE");
        assertThat(carousel.get(2).path("targetId").asLong()).isEqualTo(5L);
        for (JsonNode item : carousel) {
            assertThat(item.size()).isEqualTo(3);
            assertThat(item.path("imgUrl").asText()).isNotBlank();
        }

        // 首页最热 8 条：(like+collect) DESC, view DESC, id DESC
        ResponseEntity<String> hotResp = getWithToken("/api/home/article/hot", null);
        assertThat(hotResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode hot = body(hotResp).path("data");
        assertThat(hot).hasSize(8);
        assertThat(idsOf(hot)).containsExactly(1L, 5L, 2L, 3L, 4L, 8L, 12L, 6L);

        // 首页最新 8 条：create_time DESC, id DESC（近期梯度 15 → 8；同日同刻 8 先于 7）
        ResponseEntity<String> latestResp = getWithToken("/api/home/article/latest", null);
        assertThat(latestResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode latest = body(latestResp).path("data");
        assertThat(latest).hasSize(8);
        assertThat(idsOf(latest)).containsExactly(15L, 14L, 13L, 12L, 11L, 10L, 9L, 8L);

        // 首页热门目的地 6 宫格：可见攻略数 DESC, id ASC
        ResponseEntity<String> dstResp = getWithToken("/api/home/destination/hot", null);
        assertThat(dstResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode dsts = body(dstResp).path("data");
        assertThat(dsts).hasSize(6);
        assertThat(idsOf(dsts)).containsExactly(1L, 4L, 3L, 5L, 6L, 2L);
        List<Long> dstCounts = new ArrayList<>();
        for (JsonNode d : dsts) {
            dstCounts.add(d.path("articleCount").asLong());
        }
        assertThat(dstCounts).containsExactly(3L, 3L, 2L, 2L, 2L, 1L);

        // 攻略列表：仅 15 篇 APPROVED；默认 pageSize=10 → 第 1 页 10 条、第 2 页 5 条
        ResponseEntity<String> page1Resp = getWithToken("/api/article/page", null);
        assertThat(page1Resp.getStatusCodeValue()).isEqualTo(200);
        JsonNode page1 = body(page1Resp).path("data");
        assertThat(page1.path("total").asLong()).isEqualTo(15L);
        assertThat(page1.path("pages").asLong()).isEqualTo(2L);
        assertThat(idsOf(page1.path("records"))).containsExactly(15L, 14L, 13L, 12L, 11L, 10L, 9L, 8L, 7L, 6L);

        JsonNode page2 = body(getWithToken("/api/article/page?pageNum=2&pageSize=10", null)).path("data");
        assertThat(page2.path("total").asLong()).isEqualTo(15L);
        assertThat(idsOf(page2.path("records"))).containsExactly(5L, 4L, 3L, 2L, 1L);

        // 后台看板（管理员 Token）
        String admin = adminToken();
        ResponseEntity<String> overviewResp = getWithToken("/api/admin/stats/overview", admin);
        assertThat(overviewResp.getStatusCodeValue()).isEqualTo(200);
        String raw = overviewResp.getBody();
        assertThat(raw).doesNotContain("password").doesNotContain("$2a$");
        JsonNode data = body(overviewResp).path("data");

        // 用户总数 = 7（含管理员与禁用账号，全部 deleted=0）
        assertThat(data.path("userCount").asLong()).isEqualTo(7L);
        // 攻略总数 = 19（全部未删，五态均计入）
        assertThat(data.path("articleCount").asLong()).isEqualTo(19L);
        // 今日新增用户：youyou 以 NOW() 造数 → 至少 1，且与库内当日零点起 SQL 聚合完全一致
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        long expectedTodayUsers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM `user` WHERE deleted = 0 AND create_time >= ? AND create_time < ?",
                Long.class, Timestamp.valueOf(dayStart), Timestamp.valueOf(dayStart.plusDays(1)));
        assertThat(expectedTodayUsers).isGreaterThanOrEqualTo(1L);
        assertThat(data.path("todayUserCount").asLong()).isEqualTo(expectedTodayUsers);
        // 今日新增攻略：文章 14 / 15（通过态）+ 17（待审）以 NOW() 相对时间造数 → 至少 3，与 SQL 完全一致
        long expectedTodayArticles = jdbc.queryForObject(
                "SELECT COUNT(*) FROM article WHERE deleted = 0 AND create_time >= ? AND create_time < ?",
                Long.class, Timestamp.valueOf(dayStart), Timestamp.valueOf(dayStart.plusDays(1)));
        assertThat(expectedTodayArticles).isGreaterThanOrEqualTo(3L);
        assertThat(data.path("todayArticleCount").asLong()).isEqualTo(expectedTodayArticles);

        // 看板热门 TOP10：仅 APPROVED；热度 DESC → view DESC → id DESC（10 与 7 同为 5 热 / 120 浏览，id 大者在前）
        JsonNode hotTop = data.path("hotArticles");
        assertThat(hotTop).hasSize(10);
        assertThat(idsOf(hotTop)).containsExactly(1L, 5L, 2L, 3L, 4L, 8L, 12L, 6L, 10L, 7L);
        JsonNode top1 = hotTop.get(0);
        assertThat(top1.path("title").asText()).isEqualTo("三亚五日亲子自由行：亚龙湾与蜈支洲岛全攻略");
        assertThat(top1.path("coverImg").asText()).isEqualTo("/uploads/seed/sanya-family.jpg");
        assertThat(top1.path("authorNickname").asText()).isEqualTo("小海");
        assertThat(top1.path("viewCount").asInt()).isEqualTo(520);
        assertThat(top1.path("likeCount").asInt()).isEqualTo(5);
        assertThat(top1.path("collectCount").asInt()).isEqualTo(5);
        // 同热度破缺对：第 9 名 10、第 10 名 7
        assertThat(hotTop.get(8).path("id").asLong()).isEqualTo(10L);
        assertThat(hotTop.get(9).path("id").asLong()).isEqualTo(7L);
        assertThat(hotTop.get(8).path("viewCount").asInt()).isEqualTo(120);
        assertThat(hotTop.get(9).path("viewCount").asInt()).isEqualTo(120);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private List<Long> idsOf(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : array) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }

    private String encode(String value) {
        // TestRestTemplate 会对 String URL 做一次 UTF-8 百分号编码，这里必须传原文，预编码会双重编码
        return value;
    }
}