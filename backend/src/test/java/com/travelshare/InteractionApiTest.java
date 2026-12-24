package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 点赞 / 收藏集成测试（FR-ACT-01 / FR-ACT-02 / GDD §3）。
 *
 * <p>覆盖：登录档权限、非可见目标统一 400 且无脏数据、点赞 / 收藏完整闭环与唯一索引防重、
 * 物理删除后可复赞 / 复藏、取消未点赞 400、计数下限防下溢、计数与记录表强一致、
 * update_time 不被互动扰动、与 T3 详情的 liked / collected / 计数联动。
 */
class InteractionApiTest extends ReadApiTestSupport {

    private static final LocalDateTime FIXED = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

    // ------------------------------------------------------------------
    // 1. 权限
    // ------------------------------------------------------------------

    @Test
    void guestInteractionRequiresLogin() throws Exception {
        String token = registerAndLogin("author", "123456");
        long uid = userIdOf("author");
        long articleId = insertArticle(uid, insertDestination("目的地"), "通过态攻略", "正文", 2, 0);

        assertErrorEnvelope(postJson("/api/like/" + articleId, "", null), 401);
        assertErrorEnvelope(delete("/api/like/" + articleId, null), 401);
        assertErrorEnvelope(postJson("/api/collect/" + articleId, "", null), 401);
        assertErrorEnvelope(delete("/api/collect/" + articleId, null), 401);

        // 无脏数据：计数不变、记录表为空
        assertCounts(articleId, 0, 0, 0);
        assertThat(countRows("like_record", articleId)).isZero();
        assertThat(countRows("collect_record", articleId)).isZero();
        assertThat(token).isNotBlank();
    }

    // ------------------------------------------------------------------
    // 2. 非可见目标统一 400（GDD §3 统一前置）
    // ------------------------------------------------------------------

    @Test
    void nonVisibleTargetsRejectedForAllInteractions() throws Exception {
        String token = registerAndLogin("author", "123456");
        long uid = userIdOf("author");
        long dst = insertDestination("目的地");
        long draft = insertArticle(uid, dst, "草稿", "正文", 0, 0);
        long pending = insertArticle(uid, dst, "待审", "正文", 1, 0);
        long rejected = insertArticle(uid, dst, "驳回", "正文", 3, 0);
        long offShelf = insertArticle(uid, dst, "下架", "正文", 4, 0);
        long deleted = insertArticle(uid, dst, "已删通过态", "正文", 2, 1);
        long[] targets = {draft, pending, rejected, offShelf, deleted, 999999L};

        for (long id : targets) {
            assertErrorEnvelope(postJson("/api/like/" + id, "", token), 400);
            assertErrorEnvelope(delete("/api/like/" + id, token), 400);
            assertErrorEnvelope(postJson("/api/collect/" + id, "", token), 400);
            assertErrorEnvelope(delete("/api/collect/" + id, token), 400);
        }
        // 记录表无脏数据
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM like_record", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM collect_record", Integer.class)).isZero();
        // 计数无脏数据
        for (long id : new long[] {draft, pending, rejected, offShelf, deleted}) {
            assertCounts(id, 0, 0, 0);
        }
    }

    // ------------------------------------------------------------------
    // 3. 点赞闭环与防重
    // ------------------------------------------------------------------

    @Test
    void likeCycleWithDuplicateProtectionAndReLike() throws Exception {
        String tokenA = registerAndLogin("usera", "123456");
        long uidA = userIdOf("usera");
        String tokenB = registerAndLogin("userb", "123456");
        long uidB = userIdOf("userb");
        long articleId = insertArticle(uidA, insertDestination("目的地"), "点赞攻略", "<p>正文</p>", "正文",
                3, 1000, 0, 0, 0, 0, 2, 0, FIXED);

        // 首次点赞：liked=true，like_count 0→1，记录表一行，update_time 不变
        ResponseEntity<String> first = postJson("/api/like/" + articleId, "", tokenA);
        assertThat(first.getStatusCodeValue()).isEqualTo(200);
        JsonNode firstData = body(first).path("data");
        assertThat(firstData.path("articleId").asLong()).isEqualTo(articleId);
        assertThat(firstData.path("liked").asBoolean()).isTrue();
        assertThat(firstData.path("likeCount").asInt()).isEqualTo(1);
        assertCounts(articleId, 1, 0, 0);
        assertThat(countRows("like_record", articleId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT create_time FROM like_record WHERE user_id = ? AND article_id = ?",
                Timestamp.class, uidA, articleId)).isNotNull();
        assertUpdateTimeUnchanged(articleId);

        // 重复点赞：唯一索引兜底 → 400，计数保持 1、记录不增
        assertErrorEnvelope(postJson("/api/like/" + articleId, "", tokenA), 400);
        assertCounts(articleId, 1, 0, 0);
        assertThat(countRows("like_record", articleId)).isEqualTo(1);

        // 取消点赞：物理删行，like_count 1→0
        ResponseEntity<String> cancel = delete("/api/like/" + articleId, tokenA);
        assertThat(cancel.getStatusCodeValue()).isEqualTo(200);
        JsonNode cancelData = body(cancel).path("data");
        assertThat(cancelData.path("liked").asBoolean()).isFalse();
        assertThat(cancelData.path("likeCount").asInt()).isZero();
        assertCounts(articleId, 0, 0, 0);
        assertThat(countRows("like_record", articleId)).isZero();

        // 重复取消：400，计数保持 0
        assertErrorEnvelope(delete("/api/like/" + articleId, tokenA), 400);
        assertCounts(articleId, 0, 0, 0);

        // 物理删除后可再次点赞
        ResponseEntity<String> again = postJson("/api/like/" + articleId, "", tokenA);
        assertThat(again.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(again).path("data").path("likeCount").asInt()).isEqualTo(1);

        // 另一用户点赞：累计到 2
        ResponseEntity<String> other = postJson("/api/like/" + articleId, "", tokenB);
        assertThat(other.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(other).path("data").path("likeCount").asInt()).isEqualTo(2);
        assertCounts(articleId, 2, 0, 0);
        assertThat(countRows("like_record", articleId)).isEqualTo(2);
        assertThat(uidB).isPositive();
    }

    @Test
    void cancelLikeKeepsCountNonNegativeWhenDataAlreadyInconsistent() throws Exception {
        String token = registerAndLogin("userc", "123456");
        long uid = userIdOf("userc");
        long articleId = insertArticle(uid, insertDestination("目的地"), "下溢防护", "正文", 2, 0);
        // 构造脏数据：记录存在但计数已是 0；取消后计数不得报错或变成无符号下溢
        insertLikeRecord(uid, articleId);

        ResponseEntity<String> resp = delete("/api/like/" + articleId, token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(resp).path("data").path("likeCount").asInt()).isZero();
        assertCounts(articleId, 0, 0, 0);
        assertThat(countRows("like_record", articleId)).isZero();
    }

    // ------------------------------------------------------------------
    // 4. 收藏闭环与防重
    // ------------------------------------------------------------------

    @Test
    void collectCycleWithDuplicateProtectionAndReCollect() throws Exception {
        String tokenA = registerAndLogin("collecta", "123456");
        long uidA = userIdOf("collecta");
        String tokenB = registerAndLogin("collectb", "123456");
        long articleId = insertArticle(uidA, insertDestination("目的地"), "收藏攻略", "<p>正文</p>", "正文",
                3, 1000, 0, 0, 0, 0, 2, 0, FIXED);

        ResponseEntity<String> first = postJson("/api/collect/" + articleId, "", tokenA);
        assertThat(first.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(first).path("data");
        assertThat(data.path("articleId").asLong()).isEqualTo(articleId);
        assertThat(data.path("collected").asBoolean()).isTrue();
        assertThat(data.path("collectCount").asInt()).isEqualTo(1);
        assertCounts(articleId, 0, 1, 0);
        assertThat(countRows("collect_record", articleId)).isEqualTo(1);
        assertUpdateTimeUnchanged(articleId);
        assertThat(uidA).isPositive();

        // 重复收藏 400，计数保持 1
        assertErrorEnvelope(postJson("/api/collect/" + articleId, "", tokenA), 400);
        assertCounts(articleId, 0, 1, 0);
        assertThat(countRows("collect_record", articleId)).isEqualTo(1);

        // 取消收藏：物理删行，collect_count 1→0
        ResponseEntity<String> cancel = delete("/api/collect/" + articleId, tokenA);
        assertThat(cancel.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(cancel).path("data").path("collected").asBoolean()).isFalse();
        assertThat(body(cancel).path("data").path("collectCount").asInt()).isZero();
        assertCounts(articleId, 0, 0, 0);
        assertThat(countRows("collect_record", articleId)).isZero();

        // 重复取消 400
        assertErrorEnvelope(delete("/api/collect/" + articleId, tokenA), 400);
        assertCounts(articleId, 0, 0, 0);

        // 再次收藏成功
        assertThat(postJson("/api/collect/" + articleId, "", tokenA).getStatusCodeValue()).isEqualTo(200);
        // 另一用户收藏累计到 2
        ResponseEntity<String> other = postJson("/api/collect/" + articleId, "", tokenB);
        assertThat(body(other).path("data").path("collectCount").asInt()).isEqualTo(2);
        assertCounts(articleId, 0, 2, 0);
        assertThat(countRows("collect_record", articleId)).isEqualTo(2);
    }

    // ------------------------------------------------------------------
    // 5. 与 T3 详情联动
    // ------------------------------------------------------------------

    @Test
    void interactionStateReflectsInArticleDetail() throws Exception {
        String token = registerAndLogin("reader", "123456");
        long uid = userIdOf("reader");
        long articleId = insertArticle(uid, insertDestination("目的地"), "联动攻略", "<p>正文</p>", "正文",
                3, 1000, 0, 0, 0, 0, 2, 0, FIXED);

        // 初始：未赞未藏
        JsonNode before = body(getWithToken("/api/article/" + articleId, token)).path("data");
        assertThat(before.path("liked").asBoolean()).isFalse();
        assertThat(before.path("collected").asBoolean()).isFalse();
        assertThat(before.path("likeCount").asInt()).isZero();
        assertThat(before.path("collectCount").asInt()).isZero();

        assertThat(postJson("/api/like/" + articleId, "", token).getStatusCodeValue()).isEqualTo(200);
        assertThat(postJson("/api/collect/" + articleId, "", token).getStatusCodeValue()).isEqualTo(200);

        // 点赞 / 收藏后：详情 liked=true、collected=true，计数与库内一致
        JsonNode after = body(getWithToken("/api/article/" + articleId, token)).path("data");
        assertThat(after.path("liked").asBoolean()).isTrue();
        assertThat(after.path("collected").asBoolean()).isTrue();
        assertThat(after.path("likeCount").asInt()).isEqualTo(1);
        assertThat(after.path("collectCount").asInt()).isEqualTo(1);
        assertThat(after.path("viewCount").asInt()).isEqualTo(2);

        // 游客视角：计数可见，但 liked / collected 恒 false
        JsonNode guest = body(getWithToken("/api/article/" + articleId, null)).path("data");
        assertThat(guest.path("liked").asBoolean()).isFalse();
        assertThat(guest.path("collected").asBoolean()).isFalse();
        assertThat(guest.path("likeCount").asInt()).isEqualTo(1);
        assertThat(guest.path("collectCount").asInt()).isEqualTo(1);

        // 取消后恢复 false / 0
        assertThat(delete("/api/like/" + articleId, token).getStatusCodeValue()).isEqualTo(200);
        assertThat(delete("/api/collect/" + articleId, token).getStatusCodeValue()).isEqualTo(200);
        JsonNode cancelled = body(getWithToken("/api/article/" + articleId, token)).path("data");
        assertThat(cancelled.path("liked").asBoolean()).isFalse();
        assertThat(cancelled.path("collected").asBoolean()).isFalse();
        assertThat(cancelled.path("likeCount").asInt()).isZero();
        assertThat(cancelled.path("collectCount").asInt()).isZero();
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private ResponseEntity<String> delete(String path, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    private void assertCounts(long articleId, int like, int collect, int comment) {
        java.util.Map<String, Object> row = jdbc.queryForMap(
                "SELECT like_count, collect_count, comment_count FROM article WHERE id = ?", articleId);
        assertThat(((Number) row.get("like_count")).intValue()).isEqualTo(like);
        assertThat(((Number) row.get("collect_count")).intValue()).isEqualTo(collect);
        assertThat(((Number) row.get("comment_count")).intValue()).isEqualTo(comment);
    }

    private int countRows(String table, long articleId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE article_id = ?", Integer.class,
                articleId);
    }

    private void assertUpdateTimeUnchanged(long articleId) {
        assertThat(jdbc.queryForObject("SELECT update_time FROM article WHERE id = ?", Timestamp.class, articleId))
                .isEqualTo(Timestamp.valueOf(FIXED));
    }
}