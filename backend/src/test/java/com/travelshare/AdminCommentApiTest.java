package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 后台评论治理集成测试（FR-ADMIN-COMMENT-01 / GDD FR-ACT-04 恒等可见评论数）。
 *
 * <p>覆盖：ADMIN 权限边界（401 / 403）、后台列表仅未删评论且带评论者昵称与攻略标题（含已删攻略溯源）、
 * 管理员强制删除他人评论 → deleted=1 + comment_count-1 + 前后台消失、重复删除 404 不双扣、
 * 已下架攻略下历史评论仍可删且计数准确同步（扣减 SQL 不限定攻略状态）。
 */
class AdminCommentApiTest extends ReadApiTestSupport {

    private static final Set<String> ADMIN_COMMENT_FIELDS = new HashSet<>(Arrays.asList(
            "id", "articleId", "articleTitle", "articleStatus", "articleDeleted",
            "authorId", "authorNickname", "authorAvatar", "content", "createTime"));

    // ------------------------------------------------------------------
    // 1. 统一权限边界
    // ------------------------------------------------------------------

    @Test
    void adminCommentEndpointsRejectGuestAndNormalUser() throws Exception {
        String userToken = registerAndLogin("cnormal", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/comment/page", null), 401);
        assertErrorEnvelope(delete("/api/admin/comment/1", null), 401);
        assertErrorEnvelope(getWithToken("/api/admin/comment/page", userToken), 403);
        assertErrorEnvelope(delete("/api/admin/comment/1", userToken), 403);
    }

    // ------------------------------------------------------------------
    // 2. 后台评论列表：范围、JOIN 装配、已删攻略溯源、筛选与分页
    // ------------------------------------------------------------------

    @Test
    void pageAssemblesAuthorAndArticleWithDeletedArticleTraceability() throws Exception {
        String admin = adminToken();
        long authorId = userIdOf("admin");
        String commenterToken = registerAndLogin("commenter1", "123456");
        long commenterId = userIdOf("commenter1");
        jdbc.update("UPDATE user SET nickname = ?, avatar = ? WHERE id = ?",
                "评论者甲", "/uploads/commenter.jpg", commenterId);
        assertThat(commenterToken).isNotBlank();

        long dst = insertDestination("评论治理目的地");
        long aliveArticle = insertArticle(authorId, dst, "正常攻略标题", "正文", 2, 0);
        long deletedArticle = insertArticle(authorId, dst, "已删攻略标题", "正文", 2, 1);
        long otherArticle = insertArticle(authorId, dst, "另一篇攻略标题", "正文", 2, 0);

        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 9, 0, 0);
        long c1 = insertComment(commenterId, aliveArticle, "第一条正常评论", 0, t0);
        long c2 = insertComment(commenterId, aliveArticle, "已删评论不该出现", 1, t0.plusMinutes(1));
        long c3 = insertComment(commenterId, deletedArticle, "已删攻略下的评论", 0, t0.plusMinutes(2));
        long c4 = insertComment(commenterId, otherArticle, "第三条评论", 0, t0.plusMinutes(3));
        // 同刻破缺：c5 与 c4 同时间，id 更大排在前
        long c5 = insertComment(commenterId, otherArticle, "第四条同刻评论", 0, t0.plusMinutes(3));

        // 默认分页：仅未删评论 4 条，create_time DESC, id DESC
        ResponseEntity<String> pageResp = getWithToken("/api/admin/comment/page", admin);
        assertThat(pageResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(pageResp).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(4);
        assertThat(idsOf(data.path("records"))).containsExactly(c5, c4, c3, c1);
        assertThat(idsOf(data.path("records"))).doesNotContain(c2);
        assertThat(pageResp.getBody()).doesNotContain("password").doesNotContain("commenter1");

        // 字段集合 + 评论者昵称头像 + 攻略标题
        JsonNode first = data.path("records").get(0);
        assertThat(fieldNames(first)).containsExactlyInAnyOrderElementsOf(ADMIN_COMMENT_FIELDS);
        assertThat(first.path("authorId").asLong()).isEqualTo(commenterId);
        assertThat(first.path("authorNickname").asText()).isEqualTo("评论者甲");
        assertThat(first.path("authorAvatar").asText()).isEqualTo("/uploads/commenter.jpg");
        assertThat(first.path("content").asText()).isEqualTo("第四条同刻评论");
        assertThat(first.path("articleId").asLong()).isEqualTo(otherArticle);
        assertThat(first.path("articleTitle").asText()).isEqualTo("另一篇攻略标题");
        assertThat(first.path("articleStatus").asInt()).isEqualTo(2);
        assertThat(first.path("articleDeleted").asInt()).isZero();

        // 已逻辑删攻略下的评论仍可溯源：标题带出且 articleDeleted = 1
        JsonNode trace = data.path("records").get(2);
        assertThat(trace.path("id").asLong()).isEqualTo(c3);
        assertThat(trace.path("articleId").asLong()).isEqualTo(deletedArticle);
        assertThat(trace.path("articleTitle").asText()).isEqualTo("已删攻略标题");
        assertThat(trace.path("articleDeleted").asInt()).isEqualTo(1);

        // 关键词：匹配评论内容或攻略标题，转义 LIKE 通配符
        JsonNode byContent = body(getWithToken("/api/admin/comment/page?keyword=" + encode("正常评论"), admin))
                .path("data");
        assertThat(byContent.path("total").asLong()).isEqualTo(1);
        assertThat(byContent.path("records").get(0).path("id").asLong()).isEqualTo(c1);
        JsonNode byTitle = body(getWithToken("/api/admin/comment/page?keyword=" + encode("另一篇攻略"), admin))
                .path("data");
        assertThat(byTitle.path("total").asLong()).isEqualTo(2);
        assertThat(idsOf(byTitle.path("records"))).containsExactly(c5, c4);
        assertThat(body(getWithToken("/api/admin/comment/page?keyword=%25", admin)).path("data").path("total").asLong())
                .isZero();

        // articleId 筛选
        JsonNode byArticle = body(getWithToken("/api/admin/comment/page?articleId=" + aliveArticle, admin))
                .path("data");
        assertThat(byArticle.path("total").asLong()).isEqualTo(1);
        assertThat(byArticle.path("records").get(0).path("id").asLong()).isEqualTo(c1);

        // 分页：pageSize=2 → 2 页
        JsonNode page1 = body(getWithToken("/api/admin/comment/page?pageNum=1&pageSize=2", admin)).path("data");
        assertThat(page1.path("records")).hasSize(2);
        assertThat(page1.path("pages").asLong()).isEqualTo(2);
        assertThat(idsOf(page1.path("records"))).containsExactly(c5, c4);
        JsonNode page2 = body(getWithToken("/api/admin/comment/page?pageNum=2&pageSize=2", admin)).path("data");
        assertThat(idsOf(page2.path("records"))).containsExactly(c3, c1);
        // 上限 50
        assertThat(body(getWithToken("/api/admin/comment/page?pageSize=100", admin)).path("data")
                .path("records")).hasSize(4);
    }

    // ------------------------------------------------------------------
    // 3. 管理员强制删除他人评论：逻辑删 + 计数 -1 + 前后台消失 + 重复删 404 不双扣
    // ------------------------------------------------------------------

    @Test
    void adminDeletesOthersCommentLogicallyAndDecrementsOnce() throws Exception {
        String admin = adminToken();
        String author = registerAndLogin("carticleauthor", "123456");
        String commenter = registerAndLogin("cwriter", "123456");
        long authorId = userIdOf("carticleauthor");
        long dst = insertDestination("评论删除目的地");
        long articleId = insertArticle(authorId, dst, "可评论攻略", "正文", 2, 0);
        assertThat(author).isNotBlank();

        // 通过真实接口发表 2 条评论（comment_count = 2）
        long commentA = createComment(commenter, articleId, "违规评论A");
        long commentB = createComment(commenter, articleId, "正常评论B");
        assertCommentCount(articleId, 2);

        // 管理员删除他人评论 A：200，deleted=1，comment_count 2→1
        assertThat(delete("/api/admin/comment/" + commentA, admin).getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, commentA))
                .isEqualTo(1);
        assertCommentCount(articleId, 1);

        // 前台评论列表立即消失（只剩 B）
        JsonNode publicList = body(getWithToken("/api/comment?articleId=" + articleId, null)).path("data");
        assertThat(publicList.path("total").asLong()).isEqualTo(1);
        assertThat(publicList.path("records").get(0).path("id").asLong()).isEqualTo(commentB);

        // 后台评论列表同样只剩 B
        JsonNode adminList = body(getWithToken("/api/admin/comment/page?articleId=" + articleId, admin))
                .path("data");
        assertThat(adminList.path("total").asLong()).isEqualTo(1);
        assertThat(adminList.path("records").get(0).path("id").asLong()).isEqualTo(commentB);

        // 重复删除同一条：404 且不再扣减（comment_count 仍为 1）
        assertErrorEnvelope(delete("/api/admin/comment/" + commentA, admin), 404);
        assertCommentCount(articleId, 1);

        // 删除不存在的评论：404，计数不变
        assertErrorEnvelope(delete("/api/admin/comment/999999", admin), 404);
        assertCommentCount(articleId, 1);

        // 原评论者本人也无法再删（已删 → 404），计数不变
        assertErrorEnvelope(delete("/api/comment/" + commentA, commenter), 404);
        assertCommentCount(articleId, 1);
    }

    // ------------------------------------------------------------------
    // 4. 已下架 / 已删攻略下的历史评论仍可删且计数准确减 1
    // ------------------------------------------------------------------

    @Test
    void adminCanDeleteCommentOnOffShelfAndDeletedArticleWithCountSynced() throws Exception {
        String admin = adminToken();
        long authorId = userIdOf("admin");
        String commenter = registerAndLogin("chistory", "123456");
        long commenterId = userIdOf("chistory");
        long dst = insertDestination("历史评论目的地");
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 9, 0, 0);

        // 已下架攻略（status=4），历史评论 1 条，comment_count=1
        long offShelfArticle = insertArticle(authorId, dst, "已下架攻略标题", "正文", 4, 0);
        long offComment = insertComment(commenterId, offShelfArticle, "下架攻略下的旧评论", 0, t0);
        jdbc.update("UPDATE article SET comment_count = 1 WHERE id = ?", offShelfArticle);

        // 已逻辑删攻略（deleted=1），历史评论 1 条，comment_count=1
        long deletedArticle = insertArticle(authorId, dst, "已删攻略评论溯源", "正文", 2, 1);
        long delComment = insertComment(commenterId, deletedArticle, "已删攻略下的旧评论", 0, t0.plusMinutes(1));
        jdbc.update("UPDATE article SET comment_count = 1 WHERE id = ?", deletedArticle);
        assertThat(commenter).isNotBlank();

        // 后台列表可定位到这两条历史评论（已下架 status=4；已删攻略 articleDeleted=1）
        JsonNode list = body(getWithToken("/api/admin/comment/page", admin)).path("data");
        assertThat(list.path("total").asLong()).isEqualTo(2);
        boolean sawOffShelf = false;
        boolean sawDeleted = false;
        for (JsonNode row : list.path("records")) {
            if (row.path("id").asLong() == offComment) {
                sawOffShelf = true;
                assertThat(row.path("articleStatus").asInt()).isEqualTo(4);
                assertThat(row.path("articleDeleted").asInt()).isZero();
            }
            if (row.path("id").asLong() == delComment) {
                sawDeleted = true;
                assertThat(row.path("articleDeleted").asInt()).isEqualTo(1);
                assertThat(row.path("articleTitle").asText()).isEqualTo("已删攻略评论溯源");
            }
        }
        assertThat(sawOffShelf).isTrue();
        assertThat(sawDeleted).isTrue();

        // 删除已下架攻略下的评论：200，逻辑删，comment_count 1→0（扣减不带 status=2 限制）
        assertThat(delete("/api/admin/comment/" + offComment, admin).getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, offComment))
                .isEqualTo(1);
        assertCommentCount(offShelfArticle, 0);
        assertThat(jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, offShelfArticle))
                .isEqualTo(4);

        // 删除已删攻略下的评论：同样 200 且 comment_count 1→0
        assertThat(delete("/api/admin/comment/" + delComment, admin).getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, delComment))
                .isEqualTo(1);
        assertCommentCount(deletedArticle, 0);

        // 后台列表清空
        assertThat(body(getWithToken("/api/admin/comment/page", admin)).path("data").path("total").asLong())
                .isZero();
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private long insertComment(long userId, long articleId, String content, int deleted, LocalDateTime createTime) {
        return insertKey("INSERT INTO comment (article_id, user_id, content, parent_id, deleted, create_time, "
                + "update_time) VALUES (?, ?, ?, NULL, ?, ?, ?)",
                articleId, userId, content, deleted, Timestamp.valueOf(createTime), Timestamp.valueOf(createTime));
    }

    private long createComment(String token, long articleId, String content) throws Exception {
        ResponseEntity<String> resp = postJson("/api/comment",
                "{\"articleId\":" + articleId + ",\"content\":\"" + content + "\"}", token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        return body(resp).path("data").path("id").asLong();
    }

    private ResponseEntity<String> delete(String path, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    private void assertCommentCount(long articleId, int expected) {
        assertThat(jdbc.queryForObject("SELECT comment_count FROM article WHERE id = ?", Integer.class, articleId))
                .isEqualTo(expected);
    }

    private List<Long> idsOf(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : array) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private String encode(String value) throws Exception {
        return value;
    }
}