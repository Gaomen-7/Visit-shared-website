package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

class ArticleDetailApiTest extends ArticleTestSupport {

    @Test
    void guestOpeningApprovedArticleIncrementsViewCount() throws Exception {
        long authorId = registerUser("detailauthor");
        long articleId = insertArticle(authorId, 2L, "详情-游客可见", "<p>图文正文</p>",
                "图文正文", null, 4, 2000, APPROVED, null, 0, 10, 5, 3, 2,
                "2026-10-01 09:00:00");

        JsonNode data = body(getWithToken("/api/article/" + articleId, null)).path("data");
        assertThat(data.path("id").asLong()).isEqualTo(articleId);
        assertThat(data.path("title").asText()).isEqualTo("详情-游客可见");
        assertThat(data.path("content").asText()).contains("<p>图文正文</p>");
        assertThat(data.path("authorNickname").asText()).isEqualTo("detailauthor");
        assertThat(data.path("createTime").asText()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(data.path("viewCount").asInt()).isEqualTo(11);
        assertThat(data.path("preview").asBoolean()).isFalse();
        assertThat(data.path("status").asInt()).isEqualTo(APPROVED);
        assertThat(viewCountOf(articleId)).isEqualTo(11);

        body(getWithToken("/api/article/" + articleId, null));
        assertThat(viewCountOf(articleId)).isEqualTo(12);
    }

    @Test
    void authorOpeningOwnApprovedArticleAlsoIncrements() throws Exception {
        String token = registerAndLogin("ownapproved", "123456");
        long selfId = userIdOf("ownapproved");
        long articleId = insertArticle(selfId, 1L, "自己的通过稿", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 7, 0, 0, 0, "2026-10-01 09:00:00");

        JsonNode data = body(getWithToken("/api/article/" + articleId, token)).path("data");
        assertThat(data.path("preview").asBoolean()).isFalse();
        assertThat(data.path("viewCount").asInt()).isEqualTo(8);
        assertThat(viewCountOf(articleId)).isEqualTo(8);
    }

    @Test
    void authorPreviewingNonApprovedArticlesSeesStatusAndReasonWithoutViewIncrement() throws Exception {
        String token = registerAndLogin("previewauthor", "123456");
        long selfId = userIdOf("previewauthor");

        long draft = insertWithStatus(selfId, "预览-草稿", DRAFT, null);
        long pending = insertWithStatus(selfId, "预览-待审", PENDING, null);
        long rejected = insertWithStatus(selfId, "预览-驳回", REJECTED, "正文含广告导流内容");
        long off = insertWithStatus(selfId, "预览-下架", OFF, "内容与事实不符");
        associateTag(draft, 6L);

        assertPreview(draft, token, DRAFT, null);
        assertPreview(pending, token, PENDING, null);
        assertPreview(rejected, token, REJECTED, "正文含广告导流内容");
        assertPreview(off, token, OFF, "内容与事实不符");
    }

    @Test
    void nonAuthorAndGuestGetUniformInvisibleResponse() throws Exception {
        String authorToken = registerAndLogin("privateauthor", "123456");
        long authorId = userIdOf("privateauthor");
        String otherToken = registerAndLogin("otherviewer", "123456");

        long draft = insertWithStatus(authorId, "不可见-草稿", DRAFT, null);
        long pending = insertWithStatus(authorId, "不可见-待审", PENDING, null);
        long rejected = insertWithStatus(authorId, "不可见-驳回", REJECTED, "驳回理由");
        long off = insertWithStatus(authorId, "不可见-下架", OFF, "下架理由");
        long deleted = insertArticle(authorId, 1L, "不可见-已删", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        Set<String> messages = new HashSet<>();
        for (long id : new long[]{draft, pending, rejected, off, deleted, 999999L}) {
            messages.add(assertInvisible(getWithToken("/api/article/" + id, otherToken)));
            messages.add(assertInvisible(getWithToken("/api/article/" + id, null)));
        }
        assertThat(messages).containsExactly("内容不存在或不可见");

        // 作者的已逻辑删攻略同样不可见（逻辑删除不可预览）。
        assertInvisible(getWithToken("/api/article/" + deleted, authorToken));
    }

    @Test
    void detailCarriesDestinationAndVisibleTags() throws Exception {
        long authorId = registerUser("detailmeta");
        long articleId = insertArticle(authorId, 3L, "详情-元信息", "正文", "正文", null,
                5, 3000, APPROVED, null, 0, 1, 0, 0, 0, "2026-10-01 09:00:00");
        associateTag(articleId, 2L);
        associateTag(articleId, 6L);

        JsonNode data = body(getWithToken("/api/article/" + articleId, null)).path("data");
        assertThat(data.path("authorId").asLong()).isEqualTo(authorId);
        assertThat(data.path("destinationId").asLong()).isEqualTo(3L);
        assertThat(data.path("destinationName").asText()).isEqualTo("云南");
        assertThat(data.path("tags").size()).isEqualTo(2);
        assertThat(data.path("tags").get(0).path("name").asText()).isEqualTo("美食");
        assertThat(data.path("tags").get(1).path("name").asText()).isEqualTo("摄影");
    }

    private void assertPreview(long articleId, String token, int status, String rejectReason)
            throws Exception {
        JsonNode data = body(getWithToken("/api/article/" + articleId, token)).path("data");
        assertThat(data.path("preview").asBoolean()).isTrue();
        assertThat(data.path("status").asInt()).isEqualTo(status);
        if (rejectReason == null) {
            assertThat(data.path("rejectReason").isNull()).isTrue();
        } else {
            assertThat(data.path("rejectReason").asText()).isEqualTo(rejectReason);
        }
        assertThat(viewCountOf(articleId)).isZero();
    }

    private String assertInvisible(ResponseEntity<String> response) throws Exception {
        assertThat(response.getStatusCodeValue()).isEqualTo(404);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(404);
        return json.path("message").asText();
    }

    private int viewCountOf(long articleId) {
        return jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, articleId);
    }
}
