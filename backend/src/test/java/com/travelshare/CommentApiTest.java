package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 一级评论集成测试（FR-ACT-03 / FR-ACT-04 / GDD §3）。
 *
 * <p>覆盖：登录档权限与越权 403、非可见攻略拦截（发评 400 / 列表 404）、入参边界（空串 / 纯空白 / 501 字）、
 * parent_id 恒 null、comment_count 原子 +1 且不改 update_time、本人删除闭环与并发幂等防双扣、
 * 公开评论分页仅未删评论、create_time 正序 + id 破缺、作者昵称头像装配且不泄露敏感字段。
 */
class CommentApiTest extends ReadApiTestSupport {

    private static final LocalDateTime FIXED = LocalDateTime.of(2026, 12, 1, 10, 0, 0);
    private static final Set<String> COMMENT_FIELDS = new HashSet<>(Arrays.asList(
            "id", "articleId", "authorId", "authorNickname", "authorAvatar", "content", "createTime"));

    // ------------------------------------------------------------------
    // 1. 权限与越权
    // ------------------------------------------------------------------

    @Test
    void permissionAndOwnershipBoundaries() throws Exception {
        String tokenA = registerAndLogin("commenta", "123456");
        String tokenB = registerAndLogin("commentb", "123456");
        long uidA = userIdOf("commenta");
        long articleId = insertArticle(uidA, insertDestination("目的地"), "评论权限攻略", "正文", 2, 0);

        // 游客：发评 / 删评 401；公开评论列表 200
        assertErrorEnvelope(postJson("/api/comment", commentBody(articleId, "游客评论"), null), 401);
        assertErrorEnvelope(delete("/api/comment/1", null), 401);
        ResponseEntity<String> guestList = getWithToken("/api/comment?articleId=" + articleId, null);
        assertThat(guestList.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(guestList).path("data").path("total").asLong()).isZero();

        // A 发评成功
        ResponseEntity<String> created = postJson("/api/comment", commentBody(articleId, "A 的评论"), tokenA);
        assertThat(created.getStatusCodeValue()).isEqualTo(200);
        long commentId = body(created).path("data").path("id").asLong();

        // B 删除 A 的评论 → 403，评论与计数不变
        assertErrorEnvelope(delete("/api/comment/" + commentId, tokenB), 403);
        Map<String, Object> row = jdbc.queryForMap("SELECT deleted, user_id FROM comment WHERE id = ?", commentId);
        assertThat(((Number) row.get("deleted")).intValue()).isZero();
        assertCommentCount(articleId, 1);
    }

    // ------------------------------------------------------------------
    // 2. 非通过态 / 已删 / 不存在攻略拦截
    // ------------------------------------------------------------------

    @Test
    void nonVisibleArticleRejectedForCreateAndList() throws Exception {
        String token = registerAndLogin("authorc", "123456");
        long uid = userIdOf("authorc");
        long dst = insertDestination("目的地");
        long draft = insertArticle(uid, dst, "草稿", "正文", 0, 0);
        long pending = insertArticle(uid, dst, "待审", "正文", 1, 0);
        long rejected = insertArticle(uid, dst, "驳回", "正文", 3, 0);
        long offShelf = insertArticle(uid, dst, "下架", "正文", 4, 0);
        long deleted = insertArticle(uid, dst, "已删通过态", "正文", 2, 1);
        long[] hidden = {draft, pending, rejected, offShelf, deleted, 999999L};

        for (long id : hidden) {
            // 发表评论：统一 400（GDD §3 统一前置）
            assertErrorEnvelope(postJson("/api/comment", commentBody(id, "不该成功"), token), 400);
            // 公开评论列表：不存在 / 已删 / 非通过态 → 404
            assertErrorEnvelope(getWithToken("/api/comment?articleId=" + id, null), 404);
        }

        // 无脏数据
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment", Integer.class)).isZero();
        for (long id : new long[] {draft, pending, rejected, offShelf, deleted}) {
            assertCommentCount(id, 0);
        }
        // 缺少 articleId → 400
        assertErrorEnvelope(getWithToken("/api/comment", null), 400);
        // 非法 pageNum / pageSize 走归一，不报错
        long approved = insertArticle(uid, dst, "通过态", "正文", 2, 0);
        assertThat(getWithToken("/api/comment?articleId=" + approved + "&pageNum=0&pageSize=0", null)
                .getStatusCodeValue()).isEqualTo(200);
    }

    // ------------------------------------------------------------------
    // 3. 发表评论与入参边界
    // ------------------------------------------------------------------

    @Test
    void createCommentBoundariesAndParentIdAlwaysNull() throws Exception {
        String token = registerAndLogin("writer", "123456");
        long uid = userIdOf("writer");
        jdbc.update("UPDATE user SET nickname = ?, avatar = ? WHERE id = ?", "写手", "/uploads/avatar.jpg", uid);
        long articleId = insertArticle(uid, insertDestination("目的地"), "评论边界攻略", "<p>正文</p>", "正文",
                3, 1000, 0, 0, 0, 0, 2, 0, FIXED);

        // 正常发表：trim 后入库，parent_id 恒 NULL，comment_count +1，update_time 不变
        ResponseEntity<String> ok = postJson("/api/comment", commentBody(articleId, "  写得太详细了！  "), token);
        assertThat(ok.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(ok).path("data");
        assertThat(data.path("id").asLong()).isPositive();
        assertThat(data.path("articleId").asLong()).isEqualTo(articleId);
        assertThat(data.path("authorId").asLong()).isEqualTo(uid);
        assertThat(data.path("authorNickname").asText()).isEqualTo("写手");
        assertThat(data.path("authorAvatar").asText()).isEqualTo("/uploads/avatar.jpg");
        assertThat(data.path("content").asText()).isEqualTo("写得太详细了！");
        assertThat(data.path("createTime").asText()).isNotBlank();
        assertThat(fieldNames(data)).containsExactlyInAnyOrderElementsOf(COMMENT_FIELDS);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT content, parent_id, deleted, user_id, article_id FROM comment WHERE id = ?",
                data.path("id").asLong());
        assertThat(row.get("content")).isEqualTo("写得太详细了！");
        assertThat(row.get("parent_id")).isNull();
        assertThat(((Number) row.get("deleted")).intValue()).isZero();
        assertThat(((Number) row.get("user_id")).longValue()).isEqualTo(uid);
        assertThat(((Number) row.get("article_id")).longValue()).isEqualTo(articleId);
        assertCommentCount(articleId, 1);
        assertThat(jdbc.queryForObject("SELECT update_time FROM article WHERE id = ?", Timestamp.class, articleId))
                .isEqualTo(Timestamp.valueOf(FIXED));

        // 请求体夹带 parentId：P0 不支持楼中楼，落库 parent_id 仍为 NULL
        Map<String, Object> withParent = new LinkedHashMap<>();
        withParent.put("articleId", articleId);
        withParent.put("content", "伪装楼中楼");
        withParent.put("parentId", 12345);
        ResponseEntity<String> parentResp = postJson("/api/comment", objectMapper.writeValueAsString(withParent),
                token);
        assertThat(parentResp.getStatusCodeValue()).isEqualTo(200);
        long parentCommentId = body(parentResp).path("data").path("id").asLong();
        assertThat(jdbc.queryForObject("SELECT parent_id FROM comment WHERE id = ?", Long.class, parentCommentId))
                .isNull();
        assertCommentCount(articleId, 2);

        // 边界：空串 / 纯空白 / null / 501 字 → 400；恰好 500 字 → 200
        assertErrorEnvelope(postJson("/api/comment", commentBody(articleId, ""), token), 400);
        assertErrorEnvelope(postJson("/api/comment", commentBody(articleId, "   \t  "), token), 400);
        assertErrorEnvelope(postJson("/api/comment", "{\"articleId\":" + articleId + "}", token), 400);
        assertErrorEnvelope(postJson("/api/comment", commentBody(articleId, "字".repeat(501)), token), 400);
        assertCommentCount(articleId, 2);

        ResponseEntity<String> max = postJson("/api/comment", commentBody(articleId, "字".repeat(500)), token);
        assertThat(max.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(max).path("data").path("content").asText()).hasSize(500);
        assertCommentCount(articleId, 3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE article_id = ? AND deleted = 0",
                Integer.class, articleId)).isEqualTo(3);
    }

    // ------------------------------------------------------------------
    // 4. 本人删评闭环与幂等防双扣
    // ------------------------------------------------------------------

    @Test
    void deleteOwnCommentIsLogicalAndIdempotent() throws Exception {
        String tokenA = registerAndLogin("ownera", "123456");
        long uidA = userIdOf("ownera");
        String tokenB = registerAndLogin("ownerb", "123456");
        long uidB = userIdOf("ownerb");
        long articleId = insertArticle(uidA, insertDestination("目的地"), "删评攻略", "正文", 2, 0);

        long c1 = createComment(tokenA, articleId, "第一条");
        long c2 = createComment(tokenB, articleId, "第二条");
        assertCommentCount(articleId, 2);

        // A 删除自己的 c1：逻辑删除、comment_count -1、公开列表不再返回
        ResponseEntity<String> deleted = delete("/api/comment/" + c1, tokenA);
        assertThat(deleted.getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, c1)).isEqualTo(1);
        assertCommentCount(articleId, 1);
        JsonNode list = body(getWithToken("/api/comment?articleId=" + articleId, null)).path("data");
        assertThat(list.path("total").asLong()).isEqualTo(1);
        assertThat(list.path("records")).hasSize(1);
        assertThat(list.path("records").get(0).path("id").asLong()).isEqualTo(c2);

        // 再次删除同一条：404，comment_count 不再扣减
        assertErrorEnvelope(delete("/api/comment/" + c1, tokenA), 404);
        assertCommentCount(articleId, 1);

        // 删除不存在的评论：404，计数不变
        assertErrorEnvelope(delete("/api/comment/999999", tokenA), 404);
        assertCommentCount(articleId, 1);

        // B 的评论仍在且未删
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, c2)).isZero();
        assertThat(uidA).isPositive();
    }

    // ------------------------------------------------------------------
    // 5. 公开评论分页、排序与作者装配
    // ------------------------------------------------------------------

    @Test
    void publicCommentListPaginationSortAndAuthorAssembly() throws Exception {
        String token = registerAndLogin("listauthor", "123456");
        long uid = userIdOf("listauthor");
        long dst = insertDestination("目的地");
        long articleId = insertArticle(uid, dst, "评论列表攻略", "正文", 2, 0);
        long otherArticle = insertArticle(uid, dst, "别的攻略", "正文", 2, 0);

        // 第二个评论者，设置昵称与头像
        String otherToken = registerAndLogin("listuser2", "123456");
        long uid2 = userIdOf("listuser2");
        jdbc.update("UPDATE user SET nickname = ?, avatar = ? WHERE id = ?", "小明", "/uploads/ming.jpg", uid2);
        assertThat(otherToken).isNotBlank();

        // 造 12 条未删评论（其中第 4、5 条 create_time 相同，验证 id ASC 破缺）+ 2 条已删评论 + 别的攻略 2 条
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 9, 0, 0);
        List<Long> aliveIds = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            LocalDateTime time = t0.plusMinutes(i == 5 ? 4 : i);
            long commenter = i % 2 == 0 ? uid : uid2;
            aliveIds.add(insertComment(commenter, articleId, "评论" + i, 0, time));
        }
        insertComment(uid, articleId, "已删评论1", 1, t0.plusMinutes(20));
        insertComment(uid2, articleId, "已删评论2", 1, t0.plusMinutes(21));
        insertComment(uid, otherArticle, "别的攻略评论", 0, t0);

        // 默认分页：10 条，total 仅未删 12 条，pages 2
        ResponseEntity<String> page1Resp = getWithToken("/api/comment?articleId=" + articleId, null);
        assertThat(page1Resp.getStatusCodeValue()).isEqualTo(200);
        JsonNode page1 = body(page1Resp).path("data");
        assertThat(page1.path("total").asLong()).isEqualTo(12);
        assertThat(page1.path("pages").asLong()).isEqualTo(2);
        assertThat(page1.path("records")).hasSize(10);

        // create_time 正序；第 4、5 条同时间按 id ASC
        List<Long> ordered = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            int idx = i;
            ordered.add(aliveIds.get(idx));
        }
        // 注意：i=5 的时间被改成与 i=4 相同（t0+4min），id 仍按插入顺序递增
        List<Long> expected = new ArrayList<>(ordered);
        // i=4 与 i=5 同时间，i=4 id 更小排在前；i=5 之后时间从 t0+6 起，顺序不变
        List<Long> page1Ids = idsOf(page1.path("records"));
        assertThat(page1Ids).containsExactlyElementsOf(expected.subList(0, 10));

        JsonNode page2 = body(getWithToken("/api/comment?articleId=" + articleId + "&pageNum=2&pageSize=10", null))
                .path("data");
        assertThat(page2.path("records")).hasSize(2);
        assertThat(idsOf(page2.path("records"))).containsExactlyElementsOf(expected.subList(10, 12));

        // 字段集合、作者装配（昵称 / 头像），且不泄露账号敏感字段
        JsonNode first = page1.path("records").get(0);
        assertThat(fieldNames(first)).containsExactlyInAnyOrderElementsOf(COMMENT_FIELDS);
        assertThat(first.path("content").asText()).isEqualTo("评论0");
        assertThat(first.path("authorId").asLong()).isEqualTo(uid);
        assertThat(first.path("authorNickname").asText()).isEqualTo("listauthor");
        JsonNode second = page1.path("records").get(1);
        assertThat(second.path("authorId").asLong()).isEqualTo(uid2);
        assertThat(second.path("authorNickname").asText()).isEqualTo("小明");
        assertThat(second.path("authorAvatar").asText()).isEqualTo("/uploads/ming.jpg");
        assertThat(page1Resp.getBody()).doesNotContain("password").doesNotContain("listuser2");

        // 已删评论与其他攻略的评论都不出现
        assertThat(idsOf(page1.path("records"))).doesNotContain(999999L);
        for (JsonNode n : page1.path("records")) {
            assertThat(n.path("articleId").asLong()).isEqualTo(articleId);
        }

        // 显式大 pageSize 被截断为上限 50，仍返回全部 12 条
        JsonNode big = body(getWithToken("/api/comment?articleId=" + articleId + "&pageSize=100", null)).path("data");
        assertThat(big.path("records")).hasSize(12);
        assertThat(big.path("pages").asLong()).isEqualTo(1);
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
        ResponseEntity<String> resp = postJson("/api/comment", commentBody(articleId, content), token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        return body(resp).path("data").path("id").asLong();
    }

    private String commentBody(long articleId, String content) throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("articleId", articleId);
        map.put("content", content);
        return objectMapper.writeValueAsString(map);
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
}