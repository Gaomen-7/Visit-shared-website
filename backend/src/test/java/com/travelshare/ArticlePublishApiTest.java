package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 01：状态机内核与发布端到端。
 * 双档校验、jsoup 过滤与纯文本副本、标签整体重建、出生边唯一、前台不可见、权限与信封。
 */
class ArticlePublishApiTest extends ArticleTestSupport {

    // ---------------------------------------------------------------- 草稿档

    @Test
    void saveDraftOnlyRequiresTitle() throws Exception {
        long userId = registerWithToken("draftonly");
        ResponseEntity<String> response = postArticle(
                articleJson("saveDraft", "仅标题", null, null, null, null, null, null), tokenOf(userId));

        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("id").asLong()).isPositive();
        assertThat(data.path("status").asInt()).isEqualTo(DRAFT);
    }

    @Test
    void draftTitleBoundsAreOneToFifty() throws Exception {
        long userId = registerWithToken("drafttitle");

        assertThat(postArticle(articleJson("saveDraft", "", null, null, null, null, null, null),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(400);
        assertThat(postArticle(articleJson("saveDraft", null, null, null, null, null, null, null),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(400);

        assertThat(postArticle(articleJson("saveDraft", "a", null, null, null, null, null, null),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(articleJson("saveDraft", "a".repeat(50), null, null, null, null, null, null),
                tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(postArticle(articleJson("saveDraft", "a".repeat(51),
                null, null, null, null, null, null), tokenOf(userId)), 400);
    }

    /**
     * 草稿档也做「可落库值边界」校验，是有意收紧（存储层防脏数据），不是遗漏。
     * 构成性字段只属于 submit 档；这里固定前者，避免后续被当成 bug「修松」。
     */
    @Test
    void draftTierAlsoAppliesStoredValueBoundaries() throws Exception {
        long userId = registerWithToken("draftbounds");

        assertErrorEnvelope(postArticle(articleJson("saveDraft", "草稿天数零", 1L, List.of(1L),
                "/uploads/c.png", "正文", 0, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("saveDraft", "草稿天数超", 1L, List.of(1L),
                "/uploads/c.png", "正文", 366, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("saveDraft", "草稿花费负", 1L, List.of(1L),
                "/uploads/c.png", "正文", 3, -1), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("saveDraft", "草稿标签四", 1L,
                List.of(1L, 2L, 3L, 4L), "/uploads/c.png", "正文", 3, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("saveDraft", "草稿正文超限", 1L, List.of(1L),
                "/uploads/c.png", "a".repeat(50001), 3, 1000), tokenOf(userId)), 400);

        // 边界值本身仍可存草稿。
        assertThat(postArticle(articleJson("saveDraft", "草稿天数下限", 1L, List.of(1L),
                "/uploads/c.png", "正文", 1, 0), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(articleJson("saveDraft", "草稿天数上限", 1L, List.of(1L),
                "/uploads/c.png", "正文", 365, 999999), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(articleJson("saveDraft", "草稿正文上限", 1L, List.of(1L),
                "/uploads/c.png", "a".repeat(50000), 3, 1000), tokenOf(userId)).getStatusCodeValue())
                .isEqualTo(200);
    }

    // ---------------------------------------------------------------- 提交档

    @Test
    void submitRequiresDestinationTagsCoverAndContent() throws Exception {
        long userId = registerWithToken("submitfields");

        assertErrorEnvelope(postArticle(articleJson("submit", "缺目的地", null, List.of(1L),
                "/uploads/c.png", "正文", 3, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("submit", "缺标签", 1L, List.of(),
                "/uploads/c.png", "正文", 3, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("submit", "标签过多", 1L,
                List.of(1L, 2L, 3L, 4L), "/uploads/c.png", "正文", 3, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("submit", "缺封面", 1L, List.of(1L),
                null, "正文", 3, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("submit", "正文为空", 1L, List.of(1L),
                "/uploads/c.png", "", 3, 1000), tokenOf(userId)), 400);
    }

    @Test
    void submitAcceptsTagAndContentBoundaries() throws Exception {
        long userId = registerWithToken("submitbounds");

        assertThat(postArticle(validSubmitJson("标签一个", "正文", "submit"), tokenOf(userId))
                .getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(articleJson("submit", "标签三个", 1L, List.of(1L, 2L, 3L),
                "/uploads/c.png", "正文", 3, 1000), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(validSubmitJson("正文一字", "a", "submit"), tokenOf(userId))
                .getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(validSubmitJson("正文上限", "a".repeat(50000), "submit"), tokenOf(userId))
                .getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(postArticle(validSubmitJson("正文超限", "a".repeat(50001), "submit"),
                tokenOf(userId)), 400);
    }

    @Test
    void submitValidatesDaysAndCostRanges() throws Exception {
        long userId = registerWithToken("submitranges");

        assertErrorEnvelope(postArticle(articleJson("submit", "天数零", 1L, List.of(1L),
                "/uploads/c.png", "正文", 0, 1000), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("submit", "天数超", 1L, List.of(1L),
                "/uploads/c.png", "正文", 366, 1000), tokenOf(userId)), 400);
        assertThat(postArticle(articleJson("submit", "天数一下限", 1L, List.of(1L),
                "/uploads/c.png", "正文", 1, 1000), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(articleJson("submit", "天数上上限", 1L, List.of(1L),
                "/uploads/c.png", "正文", 365, 1000), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);

        assertErrorEnvelope(postArticle(articleJson("submit", "花费负", 1L, List.of(1L),
                "/uploads/c.png", "正文", 3, -1), tokenOf(userId)), 400);
        assertErrorEnvelope(postArticle(articleJson("submit", "花费超", 1L, List.of(1L),
                "/uploads/c.png", "正文", 3, 1000000), tokenOf(userId)), 400);
        assertThat(postArticle(articleJson("submit", "花费零", 1L, List.of(1L),
                "/uploads/c.png", "正文", 3, 0), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
        assertThat(postArticle(articleJson("submit", "花费上限", 1L, List.of(1L),
                "/uploads/c.png", "正文", 3, 999999), tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);
    }

    // ------------------------------------------------------- 出生边与前台可见

    @Test
    void submitCreatesPendingAndFrontendInvisible() throws Exception {
        long userId = registerWithToken("pendingbirth");
        long id = publish(userId, validSubmitJson("待审攻略", "正文", "submit"), true);

        assertThat(statusOf(id)).isEqualTo(PENDING);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
                String.class, id)).isNull();
        assertThat(publicList("").path("total").asLong()).isZero();
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);

        // 作者预览可见且不计浏览量。
        ResponseEntity<String> preview = getWithToken("/api/article/" + id, tokenOf(userId));
        assertThat(preview.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(preview).path("data");
        assertThat(data.path("preview").asBoolean()).isTrue();
        assertThat(data.path("status").asInt()).isEqualTo(PENDING);
        assertThat(data.path("viewCount").asInt()).isZero();
    }

    @Test
    void failedSubmitLeavesNoDraftBehind() throws Exception {
        long userId = registerWithToken("rollbackpublish");
        assertErrorEnvelope(postArticle(articleJson("submit", "缺封面不落库", 1L, List.of(1L),
                null, "正文", 3, 1000), tokenOf(userId)), 400);
        assertThat(countArticlesOf(userId)).isZero();
    }

    // ------------------------------------------------------------ XSS 与纯文本

    @Test
    void jsoupStripsScriptsAndDangerousAttributesAndFillsContentText() throws Exception {
        long userId = registerWithToken("xssauthor");
        long id = publish(userId, articleJson("saveDraft", "XSS 草稿", 1L, List.of(1L),
                "/uploads/c.png",
                "<p>安全<script>alert(1)</script></p><img src=\"/uploads/a.png\" onerror=\"alert(1)\">",
                null, null), false);

        String stored = jdbc.queryForObject("SELECT content FROM article WHERE id = ?", String.class, id);
        String text = jdbc.queryForObject("SELECT content_text FROM article WHERE id = ?", String.class, id);
        assertThat(stored).contains("安全").doesNotContain("script").doesNotContain("onerror");
        assertThat(text).doesNotContain("<").doesNotContain(">");
        assertThat(text).contains("安全");
    }

    @Test
    void searchUsesFreshPlainTextCopyNotMarkup() throws Exception {
        long userId = registerWithToken("searchfresh");
        long id = publish(userId, articleJson("submit", "晨光攻略", 1L, List.of(1L), "/uploads/c.png",
                "<p><span class=\"highlight\">晨光</span>里的山路</p>", 3, 1000), true);
        assertThat(audit(id, "approve", null).getStatusCodeValue()).isEqualTo(200);

        assertThat(publicList("?keyword=span").path("total").asLong()).isZero();
        assertThat(publicRecordIds(publicList("?keyword=晨光"))).containsExactly(id);
        assertThat(publicRecordIds(publicList("?keyword=highlight"))).isEmpty();
    }

    // --------------------------------------------------------------- 标签重建

    @Test
    void savingRebuildsTagRelations() throws Exception {
        long userId = registerWithToken("tagrebuild");
        long id = publish(userId, articleJson("saveDraft", "标签重建", 1L, List.of(1L, 2L),
                "/uploads/c.png", "正文", 3, 1000), false);
        assertThat(tagIdsOf(id)).containsExactly(1L, 2L);

        ResponseEntity<String> response = putArticle(id, articleJson("saveDraft", "标签重建",
                1L, List.of(3L), "/uploads/c.png", "正文", 3, 1000), tokenOf(userId));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        assertThat(tagIdsOf(id)).containsExactly(3L);
    }

    @Test
    void logicallyDeletedTagNeverEntersNewRelations() throws Exception {
        long userId = registerWithToken("deletedtag");
        jdbc.update("DELETE FROM tag WHERE name = ?", "测试待删标签");
        jdbc.update("INSERT INTO tag (name, deleted) VALUES (?, 0)", "测试待删标签");
        long deletedTagId = jdbc.queryForObject("SELECT id FROM tag WHERE name = ?", Long.class, "测试待删标签");
        jdbc.update("UPDATE tag SET deleted = 1 WHERE id = ?", deletedTagId);

        long id = publish(userId, articleJson("saveDraft", "删除标签不进关联", 1L,
                List.of(deletedTagId, 1L), "/uploads/c.png", "正文", 3, 1000), false);
        assertThat(tagIdsOf(id)).containsExactly(1L);
    }

    // ------------------------------------------------------------------- 权限

    @Test
    void writePathsRequireLoginAndAdminPathsRequireAdminRole() throws Exception {
        assertErrorEnvelope(postArticle(validSubmitJson("未登录", "正文", "submit"), null), 401);
        assertErrorEnvelope(putArticle(1L, "{\"action\":\"saveDraft\"}", null), 401);
        assertErrorEnvelope(deleteArticle(1L, null), 401);

        long userId = registerWithToken("usertoken");
        assertErrorEnvelope(getWithToken("/api/admin/article/page?status=1", tokenOf(userId)), 403);
        assertErrorEnvelope(putJson("/api/admin/article/audit",
                "{\"id\":1,\"action\":\"approve\"}", tokenOf(userId)), 403);
    }

    // ------------------------------------------------------------------- 工具

    private List<Long> tagIdsOf(long articleId) {
        return jdbc.queryForList("SELECT tag_id FROM article_tag WHERE article_id = ? ORDER BY tag_id",
                Long.class, articleId);
    }
}
