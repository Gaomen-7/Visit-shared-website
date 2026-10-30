package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * 票 03：编辑重审与作者侧守卫。
 * 四条作者侧边（④⑤⑧ + 组合提交）、pending 锁定、逻辑删除、乐观锁并发、计数解耦、正文重抽。
 */
class ArticleEditApiTest extends ArticleTestSupport {

    @Test
    void editApprovedAndSaveDraftWithdrawsImmediately() throws Exception {
        long userId = registerWithToken("withdrawapproved");
        long id = insertFull(userId, "通过待撤回", "旧正文", APPROVED, null, 0);

        ResponseEntity<String> response = putArticle(id, fullJson("saveDraft", "通过待撤回", "新正文",
                APPROVED), tokenOf(userId));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(response).path("data").path("status").asInt()).isEqualTo(DRAFT);
        assertThat(statusOf(id)).isEqualTo(DRAFT);
        assertThat(publicList("").path("total").asLong()).isZero();
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);

        ResponseEntity<String> preview = getWithToken("/api/article/" + id, tokenOf(userId));
        assertThat(preview.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(preview).path("data").path("preview").asBoolean()).isTrue();
        assertThat(body(preview).path("data").path("viewCount").asInt()).isZero();
    }

    @Test
    void rejectedAndOffBothFallBackToDraft() throws Exception {
        long userId = registerWithToken("editsideedges");
        long rejected = insertFull(userId, "驳回待编辑", "正文", REJECTED, "驳回理由", 0);
        long off = insertFull(userId, "下架待编辑", "正文", OFF, "下架原因", 0);

        assertThat(putArticle(rejected, fullJson("saveDraft", "驳回待编辑", "正文", REJECTED),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(statusOf(rejected)).isEqualTo(DRAFT);

        assertThat(putArticle(off, fullJson("saveDraft", "下架待编辑", "正文", OFF),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(statusOf(off)).isEqualTo(DRAFT);
    }

    @Test
    void submitFromRejectedIsCombinationAndClearsReason() throws Exception {
        long userId = registerWithToken("resubmitrejected");
        long id = insertFull(userId, "驳回后重投", "正文", REJECTED, "缺少目的地信息", 0);

        ResponseEntity<String> response = putArticle(id, fullJson("submit", "驳回后重投", "正文",
                REJECTED), tokenOf(userId));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(response).path("data").path("status").asInt()).isEqualTo(PENDING);
        assertThat(statusOf(id)).isEqualTo(PENDING);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
                String.class, id)).isNull();
        assertThat(publicList("").path("total").asLong()).isZero();
    }

    @Test
    void directSubmitFromMyArticlesReusesExistingContent() throws Exception {
        long userId = registerWithToken("directresubmit");
        long id = insertFull(userId, "卡片直接重投", "原有正文", REJECTED, "旧理由", 0);
        associateTag(id, 1L);

        ResponseEntity<String> response = putArticle(id, "{\"action\":\"submit\"}", tokenOf(userId));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        assertThat(statusOf(id)).isEqualTo(PENDING);
        assertThat(jdbc.queryForObject("SELECT content_text FROM article WHERE id = ?",
                String.class, id)).isEqualTo("原有正文");
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
                String.class, id)).isNull();
        assertThat(jdbc.queryForList("SELECT tag_id FROM article_tag WHERE article_id = ?",
                Long.class, id)).containsExactly(1L);
    }

    @Test
    void directSubmitStillValidatesStoredContent() throws Exception {
        long userId = registerWithToken("directinvalid");
        long id = insertArticle(userId, 1L, "缺封面不能直投", "<p>正文</p>", "正文", null,
                3, 1000, REJECTED, "理由", 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        associateTag(id, 1L);

        assertErrorEnvelope(putArticle(id, "{\"action\":\"submit\"}", tokenOf(userId)), 400);
        assertThat(statusOf(id)).isEqualTo(REJECTED);
    }

    @Test
    void pendingLockRejectsEditDeleteAndResubmit() throws Exception {
        long userId = registerWithToken("pendinglock");
        long id = insertFull(userId, "待审锁定", "正文", PENDING, null, 0);

        assertErrorEnvelope(putArticle(id, fullJson("saveDraft", "待审锁定", "改正文", PENDING),
                tokenOf(userId)), 400);
        assertErrorEnvelope(putArticle(id, fullJson("submit", "待审锁定", "改正文", PENDING),
                tokenOf(userId)), 400);
        assertErrorEnvelope(deleteArticle(id, tokenOf(userId)), 400);

        assertThat(statusOf(id)).isEqualTo(PENDING);
        assertThat(jdbc.queryForObject("SELECT content_text FROM article WHERE id = ?",
                String.class, id)).isEqualTo("正文");
    }

    @Test
    void deleteNonPendingHidesEverywhereAndCannotResurrect() throws Exception {
        long userId = registerWithToken("deleteself");
        long id = insertFull(userId, "可删除攻略", "正文", APPROVED, null, 0);

        assertThat(deleteArticle(id, tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(publicList("").path("total").asLong()).isZero();
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);
        assertErrorEnvelope(getWithToken("/api/article/" + id, tokenOf(userId)), 404);
        assertErrorEnvelope(putArticle(id, fullJson("saveDraft", "试图复活", "正文", null),
                tokenOf(userId)), 404);
        assertErrorEnvelope(deleteArticle(id, tokenOf(userId)), 404);
    }

    @Test
    void otherAuthorGetsForbidden() throws Exception {
        long owner = registerWithToken("deleteowner");
        long intruder = registerWithToken("deleteintruder");
        long id = insertFull(owner, "他人攻略", "正文", APPROVED, null, 0);

        assertErrorEnvelope(putArticle(id, fullJson("saveDraft", "他人攻略", "正文", APPROVED),
                tokenOf(intruder)), 403);
        assertErrorEnvelope(deleteArticle(id, tokenOf(intruder)), 403);
        assertThat(statusOf(id)).isEqualTo(APPROVED);
    }

    @Test
    void optimisticGuardWhenAdminOffLandsFirst() throws Exception {
        long userId = registerWithToken("raceofffirst");
        long id = insertFull(userId, "并发先下架", "正文", APPROVED, null, 0);

        assertThat(audit(id, "off", "先下架", APPROVED).getStatusCodeValue()).isEqualTo(200);
        ResponseEntity<String> withdraw = putArticle(id,
                fullJson("saveDraft", "并发先下架", "正文", APPROVED), tokenOf(userId));
        assertErrorEnvelope(withdraw, 400);
        assertThat(body(withdraw).path("message").asText()).isEqualTo("内容状态已变更，请刷新后重试");
        assertThat(statusOf(id)).isEqualTo(OFF);
    }

    @Test
    void optimisticGuardWhenWithdrawLandsFirst() throws Exception {
        long userId = registerWithToken("racewithdrawfirst");
        long id = insertFull(userId, "并发先撤回", "正文", APPROVED, null, 0);

        assertThat(putArticle(id, fullJson("saveDraft", "并发先撤回", "正文", APPROVED),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        ResponseEntity<String> off = audit(id, "off", "后下架", APPROVED);
        assertErrorEnvelope(off, 400);
        assertThat(body(off).path("message").asText()).isEqualTo("内容状态已变更，请刷新后重试");
        assertThat(statusOf(id)).isEqualTo(DRAFT);
    }

    /**
     * 真并发竞争：作者撤回（2→0）与管理员下架（2→4）同时起跑，条件更新保证恰好一胜一败。
     * 两条请求由两个线程同时发出，不依赖「先手模拟」；无论谁先拿行锁，结论都必须是唯一的。
     */
    @Test
    void realConcurrentWithdrawAndOffHaveExactlyOneWinner() throws Exception {
        long userId = registerWithToken("concurrentrace");
        long id = insertFull(userId, "真并发竞争", "正文", APPROVED, null, 0);
        String userToken = tokenOf(userId);
        String adminJwt = adminToken();
        String withdrawJson = fullJson("saveDraft", "真并发竞争", "正文", APPROVED);

        Map<String, Object> offBody = new LinkedHashMap<>();
        offBody.put("id", id);
        offBody.put("action", "off");
        offBody.put("reason", "并发下架");
        offBody.put("expectedStatus", APPROVED);
        String offJson = objectMapper.writeValueAsString(offBody);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<ResponseEntity<String>> withdraw = pool.submit(() -> {
                ready.countDown();
                start.await();
                return putArticle(id, withdrawJson, userToken);
            });
            Future<ResponseEntity<String>> off = pool.submit(() -> {
                ready.countDown();
                start.await();
                return putJson("/api/admin/article/audit", offJson, adminJwt);
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            ResponseEntity<String> withdrawResponse = withdraw.get(10, TimeUnit.SECONDS);
            ResponseEntity<String> offResponse = off.get(10, TimeUnit.SECONDS);

            ResponseEntity<String> winner = withdrawResponse.getStatusCodeValue() == 200
                    ? withdrawResponse : offResponse;
            ResponseEntity<String> loser = withdrawResponse.getStatusCodeValue() == 200
                    ? offResponse : withdrawResponse;
            assertThat(winner.getStatusCodeValue()).isEqualTo(200);
            assertErrorEnvelope(loser, 400);
            assertThat(body(loser).path("message").asText()).isEqualTo("内容状态已变更，请刷新后重试");

            assertThat(statusOf(id)).isEqualTo(
                    withdrawResponse.getStatusCodeValue() == 200 ? DRAFT : OFF);
            assertThat(publicList("").path("total").asLong()).isZero();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void countersSurviveWithdrawResubmitApprove() throws Exception {
        long userId = registerWithToken("counters");
        long id = insertArticle(userId, 1L, "计数解耦", "<p>正文</p>", "正文", "/uploads/c.png",
                3, 1000, APPROVED, null, 0, 100, 20, 10, 5, "2026-10-01 09:00:00");
        associateTag(id, 1L);

        putArticle(id, fullJson("saveDraft", "计数解耦", "正文", APPROVED), tokenOf(userId));
        putArticle(id, fullJson("submit", "计数解耦", "正文", DRAFT), tokenOf(userId));
        audit(id, "approve", null, PENDING);

        assertThat(statusOf(id)).isEqualTo(APPROVED);
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, id))
                .isEqualTo(100);
        assertThat(jdbc.queryForObject("SELECT like_count FROM article WHERE id = ?", Integer.class, id))
                .isEqualTo(20);
        assertThat(jdbc.queryForObject("SELECT collect_count FROM article WHERE id = ?", Integer.class, id))
                .isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT comment_count FROM article WHERE id = ?", Integer.class, id))
                .isEqualTo(5);
    }

    @Test
    void editingContentReextractsSearchText() throws Exception {
        long userId = registerWithToken("reextract");
        long id = insertArticle(userId, 1L, "正文重抽", "<p>旧关键词</p>", "旧关键词", "/uploads/c.png",
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        associateTag(id, 1L);

        putArticle(id, fullJson("saveDraft", "正文重抽", "新关键词", APPROVED), tokenOf(userId));
        putArticle(id, fullJson("submit", "正文重抽", "新关键词", DRAFT), tokenOf(userId));
        audit(id, "approve", null, PENDING);

        assertThat(publicRecordIds(publicList("?keyword=新关键词"))).containsExactly(id);
        assertThat(publicList("?keyword=旧关键词").path("total").asLong()).isZero();
    }

    @Test
    void failedSubmitKeepsStoredContentAndStatus() throws Exception {
        long userId = registerWithToken("failededit");
        long id = insertFull(userId, "失败不落库", "旧正文", REJECTED, "理由", 0);

        assertErrorEnvelope(putArticle(id, articleJson("submit", "失败不落库", 1L, List.of(1L),
                "/uploads/c.png", "a".repeat(50001), 3, 1000, REJECTED), tokenOf(userId)), 400);
        assertThat(statusOf(id)).isEqualTo(REJECTED);
        assertThat(jdbc.queryForObject("SELECT content_text FROM article WHERE id = ?",
                String.class, id)).isEqualTo("旧正文");
    }

    @Test
    void missingTitleWithOtherFieldsIsNotTreatedAsReuse() throws Exception {
        long userId = registerWithToken("noreuse");
        long id = insertFull(userId, "缺标题不静默复用", "正文", REJECTED, "理由", 0);

        assertErrorEnvelope(putArticle(id, articleJson("submit", null, 1L, List.of(1L),
                "/uploads/c.png", "新正文", 3, 1000, REJECTED), tokenOf(userId)), 400);
        assertThat(statusOf(id)).isEqualTo(REJECTED);
    }

    @Test
    void reasonTraceFollowsLifecycle() throws Exception {
        long userId = registerWithToken("reasonlife");
        long id = insertFull(userId, "理由生命周期", "正文", REJECTED, "理由A", 0);

        // 驳回 → 重投：进待审即清空。
        putArticle(id, fullJson("submit", "理由生命周期", "正文", REJECTED), tokenOf(userId));
        assertThat(statusOf(id)).isEqualTo(PENDING);
        assertThat(reasonOf(id)).isNull();

        // 再驳回：覆盖为理由B。
        audit(id, "reject", "理由B", PENDING);
        assertThat(statusOf(id)).isEqualTo(REJECTED);
        assertThat(reasonOf(id)).isEqualTo("理由B");

        // 再重投 → 通过 → 下架：覆盖为理由C；恢复上架后清空。
        putArticle(id, fullJson("submit", "理由生命周期", "正文", REJECTED), tokenOf(userId));
        assertThat(reasonOf(id)).isNull();
        audit(id, "approve", null, PENDING);
        audit(id, "off", "理由C", APPROVED);
        assertThat(reasonOf(id)).isEqualTo("理由C");
        audit(id, "restore", null, OFF);
        assertThat(statusOf(id)).isEqualTo(APPROVED);
        assertThat(reasonOf(id)).isNull();
    }

    // ------------------------------------------------------------------- 工具

    private String reasonOf(long id) {
        return jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, id);
    }

    private long insertFull(long userId, String title, String text, int status, String reason, int deleted) {
        return insertArticle(userId, 1L, title, "<p>" + text + "</p>", text, "/uploads/c.png",
                3, 1000, status, reason, deleted, 0, 0, 0, 0, "2026-10-01 09:00:00");
    }

    private String fullJson(String action, String title, String content, Integer expectedStatus)
            throws Exception {
        return articleJson(action, title, 1L, List.of(1L), "/uploads/c.png", content, 3, 1000,
                expectedStatus);
    }
}
