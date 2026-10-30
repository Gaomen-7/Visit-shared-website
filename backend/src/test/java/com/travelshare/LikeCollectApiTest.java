package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 01「点赞与收藏闭环（A4）」的 HTTP 判据。
 *
 * <p>接缝只有 HTTP API：所有断言都从状态码 / 统一响应信封 / data 数值观察；
 * JDBC 只用于终态核对——计数列必须等于记录行数（计数与记录行恒等）。
 */
class LikeCollectApiTest extends ArticleTestSupport {

    // ---------------------------------------------------------------- 点赞

    @Test
    void likingTwiceIsRejectedAndCountMatchesRecords() throws Exception {
        long authorId = registerWithToken("likeauthor1");
        long userId = registerWithToken("likeuser1");
        long articleId = insertApproved(authorId, "点赞-重复", "2026-10-01 09:00:00");

        JsonNode first = body(postJson("/api/like/" + articleId, null, tokenOf(userId)));
        assertThat(first.path("code").asInt()).isEqualTo(200);
        assertThat(first.path("data").path("likeCount").asInt()).isEqualTo(1);
        assertLikeConsistent(articleId);

        ResponseEntity<String> duplicate = postJson("/api/like/" + articleId, null, tokenOf(userId));
        assertErrorEnvelope(duplicate, 400);
        assertThat(body(duplicate).path("message").asText()).isEqualTo("已点赞");
        // 重复被拒后状态无副作用：计数仍 1、记录仍 1 行。
        assertThat(likeCountOf(articleId)).isEqualTo(1);
        assertLikeConsistent(articleId);
    }

    @Test
    void unlikeWithoutLikeIsRejected() throws Exception {
        long authorId = registerWithToken("likeauthor2");
        long userId = registerWithToken("likeuser2");
        long articleId = insertApproved(authorId, "点赞-未赞取消", "2026-10-01 09:00:00");

        ResponseEntity<String> response = deleteLike(articleId, tokenOf(userId));
        assertErrorEnvelope(response, 400);
        assertThat(body(response).path("message").asText()).isEqualTo("未点赞");
        assertThat(likeCountOf(articleId)).isZero();
        assertLikeConsistent(articleId);
    }

    @Test
    void unlikeThenLikeAgainSucceeds() throws Exception {
        long authorId = registerWithToken("likeauthor3");
        long userId = registerWithToken("likeuser3");
        long articleId = insertApproved(authorId, "点赞-取消后再赞", "2026-10-01 09:00:00");

        assertThat(body(postJson("/api/like/" + articleId, null, tokenOf(userId)))
                .path("data").path("likeCount").asInt()).isEqualTo(1);

        JsonNode unchecked = body(deleteLike(articleId, tokenOf(userId)));
        assertThat(unchecked.path("code").asInt()).isEqualTo(200);
        assertThat(unchecked.path("data").path("likeCount").asInt()).isZero();
        assertLikeConsistent(articleId);

        JsonNode again = body(postJson("/api/like/" + articleId, null, tokenOf(userId)));
        assertThat(again.path("code").asInt()).isEqualTo(200);
        assertThat(again.path("data").path("likeCount").asInt()).isEqualTo(1);
        assertLikeConsistent(articleId);
    }

    @Test
    void multipleUsersLikeIndependently() throws Exception {
        long authorId = registerWithToken("likeauthor4");
        long userA = registerWithToken("likeusera");
        long userB = registerWithToken("likeuserb");
        long articleId = insertApproved(authorId, "点赞-两人", "2026-10-01 09:00:00");

        body(postJson("/api/like/" + articleId, null, tokenOf(userA)));
        JsonNode second = body(postJson("/api/like/" + articleId, null, tokenOf(userB)));
        assertThat(second.path("data").path("likeCount").asInt()).isEqualTo(2);
        assertLikeConsistent(articleId);

        // A 取消只影响自己的记录行，B 的点赞仍在。
        assertThat(body(deleteLike(articleId, tokenOf(userA))).path("data").path("likeCount").asInt())
                .isEqualTo(1);
        assertLikeConsistent(articleId);
    }

    // ---------------------------------------------------------------- 收藏

    @Test
    void collectingTwiceIsRejectedAndCountMatchesRecords() throws Exception {
        long authorId = registerWithToken("collectauthor1");
        long userId = registerWithToken("collectuser1");
        long articleId = insertApproved(authorId, "收藏-重复", "2026-10-01 09:00:00");

        JsonNode first = body(postJson("/api/collect/" + articleId, null, tokenOf(userId)));
        assertThat(first.path("code").asInt()).isEqualTo(200);
        assertThat(first.path("data").path("collectCount").asInt()).isEqualTo(1);
        assertCollectConsistent(articleId);

        ResponseEntity<String> duplicate = postJson("/api/collect/" + articleId, null, tokenOf(userId));
        assertErrorEnvelope(duplicate, 400);
        assertThat(body(duplicate).path("message").asText()).isEqualTo("已收藏");
        assertThat(collectCountOf(articleId)).isEqualTo(1);
        assertCollectConsistent(articleId);
    }

    @Test
    void uncollectWithoutCollectIsRejected() throws Exception {
        long authorId = registerWithToken("collectauthor2");
        long userId = registerWithToken("collectuser2");
        long articleId = insertApproved(authorId, "收藏-未收藏取消", "2026-10-01 09:00:00");

        ResponseEntity<String> response = deleteCollect(articleId, tokenOf(userId));
        assertErrorEnvelope(response, 400);
        assertThat(body(response).path("message").asText()).isEqualTo("未收藏");
        assertCollectConsistent(articleId);
    }

    @Test
    void uncollectThenCollectAgainSucceeds() throws Exception {
        long authorId = registerWithToken("collectauthor3");
        long userId = registerWithToken("collectuser3");
        long articleId = insertApproved(authorId, "收藏-取消后再收藏", "2026-10-01 09:00:00");

        body(postJson("/api/collect/" + articleId, null, tokenOf(userId)));
        JsonNode unchecked = body(deleteCollect(articleId, tokenOf(userId)));
        assertThat(unchecked.path("data").path("collectCount").asInt()).isZero();
        assertCollectConsistent(articleId);

        JsonNode again = body(postJson("/api/collect/" + articleId, null, tokenOf(userId)));
        assertThat(again.path("data").path("collectCount").asInt()).isEqualTo(1);
        assertCollectConsistent(articleId);
    }

    // ------------------------------------------------------------ 可见性前置

    @Test
    void interactingWithNonFrontVisibleArticlesIsRejected() throws Exception {
        long authorId = registerWithToken("visauthor");
        long userId = registerWithToken("visuser");

        long draft = insertWithStatus(authorId, "互动-草稿", DRAFT, null);
        long pending = insertWithStatus(authorId, "互动-待审", PENDING, null);
        long rejected = insertWithStatus(authorId, "互动-驳回", REJECTED, "驳回理由");
        long off = insertWithStatus(authorId, "互动-下架", OFF, "下架理由");
        long deleted = insertArticle(authorId, 1L, "互动-已删", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        for (long id : new long[]{draft, pending, rejected, off, deleted, 999999L}) {
            assertErrorEnvelope(postJson("/api/like/" + id, null, tokenOf(userId)), 400);
            assertErrorEnvelope(deleteLike(id, tokenOf(userId)), 400);
            assertErrorEnvelope(postJson("/api/collect/" + id, null, tokenOf(userId)), 400);
            assertErrorEnvelope(deleteCollect(id, tokenOf(userId)), 400);
        }
        // 拒绝路径不产生记录行、也不改动计数列。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM like_record", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM collect_record", Integer.class)).isZero();
    }

    // ------------------------------------------------------------------ 鉴权

    @Test
    void interactionWriteEndpointsRequireToken() throws Exception {
        long authorId = registerWithToken("authauthor");
        long articleId = insertApproved(authorId, "互动-未登录", "2026-10-01 09:00:00");

        assertErrorEnvelope(postJson("/api/like/" + articleId, null, null), 401);
        assertErrorEnvelope(deleteLike(articleId, null), 401);
        assertErrorEnvelope(postJson("/api/collect/" + articleId, null, null), 401);
        assertErrorEnvelope(deleteCollect(articleId, null), 401);

        // 无效 Token 与未登录同档。
        assertErrorEnvelope(postJson("/api/like/" + articleId, null, "not-a-token"), 401);
    }

    // ------------------------------------------------------------ 详情 viewer 标记

    @Test
    void detailCarriesViewerInteractionFlags() throws Exception {
        long authorId = registerWithToken("flagauthor");
        long userId = registerWithToken("flaguser");
        long articleId = insertApproved(authorId, "详情-互动标记", "2026-10-01 09:00:00");

        // 游客：恒 false，绝不是 null。
        JsonNode guest = body(getWithToken("/api/article/" + articleId, null)).path("data");
        assertThat(guest.path("liked").asBoolean()).isFalse();
        assertThat(guest.path("collected").asBoolean()).isFalse();

        // 互动后本人重取 → true。
        body(postJson("/api/like/" + articleId, null, tokenOf(userId)));
        body(postJson("/api/collect/" + articleId, null, tokenOf(userId)));
        JsonNode mine = body(getWithToken("/api/article/" + articleId, tokenOf(userId))).path("data");
        assertThat(mine.path("liked").asBoolean()).isTrue();
        assertThat(mine.path("collected").asBoolean()).isTrue();

        // 另一个用户视角不受影响。
        long otherId = registerWithToken("flagother");
        JsonNode other = body(getWithToken("/api/article/" + articleId, tokenOf(otherId))).path("data");
        assertThat(other.path("liked").asBoolean()).isFalse();
        assertThat(other.path("collected").asBoolean()).isFalse();

        // 取消后回 false。
        body(deleteLike(articleId, tokenOf(userId)));
        body(deleteCollect(articleId, tokenOf(userId)));
        JsonNode after = body(getWithToken("/api/article/" + articleId, tokenOf(userId))).path("data");
        assertThat(after.path("liked").asBoolean()).isFalse();
        assertThat(after.path("collected").asBoolean()).isFalse();
    }

    @Test
    void authorPreviewKeepsInteractionFlagsFalse() throws Exception {
        String authorToken = registerAndLogin("previewflag", "123456");
        long authorId = userIdOf("previewflag");
        long draft = insertWithStatus(authorId, "预览-互动标记", DRAFT, null);

        JsonNode data = body(getWithToken("/api/article/" + draft, authorToken)).path("data");
        assertThat(data.path("preview").asBoolean()).isTrue();
        assertThat(data.path("liked").asBoolean()).isFalse();
        assertThat(data.path("collected").asBoolean()).isFalse();
    }

    // ------------------------------------------------------------ HTTP 助手

    private ResponseEntity<String> deleteLike(long articleId, String token) {
        return delete("/api/like/" + articleId, token);
    }

    private ResponseEntity<String> deleteCollect(long articleId, String token) {
        return delete("/api/collect/" + articleId, token);
    }

    private ResponseEntity<String> delete(String path, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    // ------------------------------------------------------------ JDBC 终态核对

    private int likeCountOf(long articleId) {
        return jdbc.queryForObject("SELECT like_count FROM article WHERE id = ?", Integer.class, articleId);
    }

    private int collectCountOf(long articleId) {
        return jdbc.queryForObject("SELECT collect_count FROM article WHERE id = ?", Integer.class, articleId);
    }

    /** 计数列 = 记录行数（计数与互动记录恒等）。 */
    private void assertLikeConsistent(long articleId) {
        int rows = jdbc.queryForObject("SELECT COUNT(*) FROM like_record WHERE article_id = ?",
                Integer.class, articleId);
        assertThat(likeCountOf(articleId)).isEqualTo(rows);
    }

    private void assertCollectConsistent(long articleId) {
        int rows = jdbc.queryForObject("SELECT COUNT(*) FROM collect_record WHERE article_id = ?",
                Integer.class, articleId);
        assertThat(collectCountOf(articleId)).isEqualTo(rows);
    }
}
