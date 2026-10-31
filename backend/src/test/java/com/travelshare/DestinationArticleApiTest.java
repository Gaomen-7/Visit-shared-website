package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 目的地聚合页主体：该目的地下的前台可见攻略分页（公开档 /api/destination/{id}/article/page）。
 *
 * <p>判据只从 HTTP 响应观察：分页参数与排序口径、仅前台可见行、404 口径与错误信封。
 */
class DestinationArticleApiTest extends ArticleTestSupport {

    // ------------------------------------------------------------ 前台可见性

    @Test
    void onlyFrontVisibleArticlesOfThatDestinationAppear() throws Exception {
        long authorId = registerUser("dstauthor");
        long approved = insertArticle(authorId, 2L, "聚合-通过", "正文", "正文", null,
                null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        insertArticle(authorId, 2L, "聚合-草稿", "正文", "正文", null,
                null, null, DRAFT, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        insertArticle(authorId, 2L, "聚合-待审", "正文", "正文", null,
                null, null, PENDING, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        insertArticle(authorId, 2L, "聚合-驳回", "正文", "正文", null,
                null, null, REJECTED, "驳回理由", 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        insertArticle(authorId, 2L, "聚合-下架", "正文", "正文", null,
                null, null, OFF, "下架理由", 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        // 同目的地已逻辑删的通过攻略也不可见。
        insertArticle(authorId, 2L, "聚合-已删", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");
        // 他目的地的通过攻略不属于本聚合页。
        long otherDestination = insertArticle(authorId, 1L, "聚合-他目的地", "正文", "正文", null,
                null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");

        JsonNode data = articlesData(2L, "pageSize", 50);
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(publicRecordIds(data)).containsExactly(approved).doesNotContain(otherDestination);
    }

    @Test
    void cardVoReusesFrontListShape() throws Exception {
        long authorId = registerUser("dstcard");
        insertArticle(authorId, 2L, "聚合-卡片字段", "<p>图文正文</p>", "图文正文", "/uploads/c.png",
                4, 2000, APPROVED, null, 0, 120, 18, 9, 4, "2026-10-01 09:00:00");

        JsonNode records = articlesData(2L).path("records");
        assertThat(records.size()).isEqualTo(1);
        JsonNode card = records.get(0);

        assertThat(card.path("id").isNumber()).isTrue();
        assertThat(card.path("title").asText()).isEqualTo("聚合-卡片字段");
        assertThat(card.path("coverImg").asText()).isEqualTo("/uploads/c.png");
        assertThat(card.path("authorNickname").asText()).isEqualTo("dstcard");
        assertThat(card.path("viewCount").asInt()).isEqualTo(120);
        assertThat(card.path("likeCount").asInt()).isEqualTo(18);
        assertThat(card.path("collectCount").asInt()).isEqualTo(9);
        assertThat(card.path("commentCount").asInt()).isEqualTo(4);
        assertThat(card.path("days").asInt()).isEqualTo(4);
        assertThat(card.path("cost").asInt()).isEqualTo(2000);
        assertThat(card.path("createTime").asText()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
    }

    // ---------------------------------------------------------------- 排序

    @Test
    void latestIsTheDefaultSort() throws Exception {
        long authorId = registerUser("dstlatest");
        long a = insertArticle(authorId, 2L, "聚合-最新-A", "正文", "正文", null,
                null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long b = insertArticle(authorId, 2L, "聚合-最新-B", "正文", "正文", null,
                null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long c = insertArticle(authorId, 2L, "聚合-最新-C", "正文", "正文", null,
                null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long newer = insertArticle(authorId, 2L, "聚合-最新-D", "正文", "正文", null,
                null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-02 09:00:00");

        assertThat(publicRecordIds(articlesData(2L))).containsExactly(newer, c, b, a);
        assertThat(publicRecordIds(articlesData(2L, "sort", "latest"))).containsExactly(newer, c, b, a);
    }

    @Test
    void hotSortsByLikePlusCollectThenViewThenIdDesc() throws Exception {
        long authorId = registerUser("dsthot");
        long a = insertArticle(authorId, 2L, "聚合-最热-A", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 100, 10, 5, 0, "2026-10-01 09:00:00");
        long b = insertArticle(authorId, 2L, "聚合-最热-B", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 300, 8, 7, 0, "2026-10-01 09:00:00");
        long c = insertArticle(authorId, 2L, "聚合-最热-C", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 300, 5, 10, 0, "2026-10-01 09:00:00");
        long d = insertArticle(authorId, 2L, "聚合-最热-D", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 10, 30, 20, 0, "2026-10-01 09:00:00");

        assertThat(publicRecordIds(articlesData(2L, "sort", "hot"))).containsExactly(d, c, b, a);
    }

    // ---------------------------------------------------------------- 分页

    @Test
    void defaultPageSizeIsTenAndPageBeyondLastIsEmpty() throws Exception {
        long authorId = registerUser("dstpage");
        for (int i = 1; i <= 12; i++) {
            insertArticle(authorId, 2L, String.format("聚合-分页-%02d", i), "正文", "正文", null,
                    null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        }

        JsonNode firstPage = articlesData(2L);
        assertThat(firstPage.path("records").size()).isEqualTo(10);
        assertThat(firstPage.path("total").asLong()).isEqualTo(12);
        assertThat(firstPage.path("pages").asLong()).isEqualTo(2);

        assertThat(articlesData(2L, "pageSize", 10, "pageNum", 2).path("records").size()).isEqualTo(2);
        assertThat(articlesData(2L, "pageSize", 10, "pageNum", 3).path("records").size()).isZero();
    }

    @Test
    void pageSizeIsCappedAtFifty() throws Exception {
        long authorId = registerUser("dstcap");
        for (int i = 1; i <= 55; i++) {
            insertArticle(authorId, 2L, String.format("聚合-上限-%02d", i), "正文", "正文", null,
                    null, null, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        }

        JsonNode data = articlesData(2L, "pageSize", 100);
        assertThat(data.path("records").size()).isEqualTo(50);
        assertThat(data.path("total").asLong()).isEqualTo(55);
        assertThat(data.path("pages").asLong()).isEqualTo(2);
    }

    // ------------------------------------------------------------- 404 / 400

    @Test
    void missingOrDeletedDestinationIs404WithDetailPageWording() throws Exception {
        assertInvisible(999999L);

        jdbc.update("INSERT INTO destination (name, cover_img, intro, sort, deleted)"
                + " VALUES (?, NULL, ?, 999, 0)", "聚合页-已删目的地", "已删");
        Long deletedId = jdbc.queryForObject("SELECT MAX(id) FROM destination", Long.class);
        jdbc.update("UPDATE destination SET deleted = 1 WHERE id = ?", deletedId);

        assertInvisible(deletedId);
    }

    @Test
    void illegalParametersAreRejectedWith400Envelope() throws Exception {
        assertErrorEnvelope(getArticles(1L, "sort", "foo"), 400);
        assertErrorEnvelope(getArticles(1L, "pageNum", 0), 400);
        assertErrorEnvelope(getArticles(1L, "pageSize", 0), 400);
        assertErrorEnvelope(getArticles(1L, "pageNum", "abc"), 400);
    }

    // ---------------------------------------------------------------- 工具

    private void assertInvisible(long destinationId) throws Exception {
        ResponseEntity<String> response = getArticles(destinationId);
        assertErrorEnvelope(response, 404);
        assertThat(body(response).path("message").asText()).isEqualTo("内容不存在或不可见");
    }

    private JsonNode articlesData(long destinationId, Object... keyValues) throws Exception {
        ResponseEntity<String> response = getArticles(destinationId, keyValues);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> getArticles(long destinationId, Object... keyValues) {
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromPath("/api/destination/" + destinationId + "/article/page");
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            builder.queryParam((String) keyValues[i], keyValues[i + 1]);
        }
        URI uri = builder.build().encode().toUri();
        return rest.exchange(uri, HttpMethod.GET, new HttpEntity<>(new HttpHeaders()), String.class);
    }
}
