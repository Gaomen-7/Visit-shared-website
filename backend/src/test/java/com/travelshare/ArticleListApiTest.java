package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

class ArticleListApiTest extends ArticleTestSupport {

    // ---------------------------------------------------------------- 卡片 VO

    @Test
    void cardVoCarriesDocumentedElevenFields() throws Exception {
        long authorId = registerUser("cardauthor");
        insertArticle(authorId, 2L, "卡片字段攻略", "<p>图文正文</p>", "图文正文", null,
                4, 2000, APPROVED, null, 0, 120, 18, 9, 4, "2026-10-01 09:00:00");

        JsonNode records = pageData("?pageSize=10").path("records");
        assertThat(records.size()).isEqualTo(1);
        JsonNode card = records.get(0);

        assertThat(card.path("id").isNumber()).isTrue();
        assertThat(card.path("title").asText()).isEqualTo("卡片字段攻略");
        assertThat(card.path("coverImg").isNull()).isTrue();
        assertThat(card.path("authorNickname").asText()).isEqualTo("cardauthor");
        assertThat(card.path("viewCount").asInt()).isEqualTo(120);
        assertThat(card.path("likeCount").asInt()).isEqualTo(18);
        assertThat(card.path("collectCount").asInt()).isEqualTo(9);
        assertThat(card.path("commentCount").asInt()).isEqualTo(4);
        assertThat(card.path("days").asInt()).isEqualTo(4);
        assertThat(card.path("cost").asInt()).isEqualTo(2000);
        assertThat(card.path("createTime").asText()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
    }

    // ------------------------------------------------------------- 前台可见性

    @Test
    void onlyApprovedAndNotDeletedArticlesAppear() throws Exception {
        long authorId = registerUser("statusauthor");
        long draft = insertWithStatus(authorId, "可见性-草稿", DRAFT, null);
        long pending = insertWithStatus(authorId, "可见性-待审", PENDING, null);
        long approved = insertWithStatus(authorId, "可见性-通过", APPROVED, null);
        long rejected = insertWithStatus(authorId, "可见性-驳回", REJECTED, "驳回理由");
        long off = insertWithStatus(authorId, "可见性-下架", OFF, "下架理由");
        long deleted = insertArticle(authorId, 1L, "可见性-已删", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        JsonNode data = pageData("?pageSize=50");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(recordIds(data)).containsExactly(approved);
        assertThat(recordIds(data)).doesNotContain(draft, pending, rejected, off, deleted);
    }

    // ------------------------------------------------------------------ 排序

    @Test
    void latestSortsByCreateTimeThenIdDesc() throws Exception {
        long authorId = registerUser("latestauth");
        long a = insertApproved(authorId, "最新-A", "2026-10-01 09:00:00");
        long b = insertApproved(authorId, "最新-B", "2026-10-01 09:00:00");
        long c = insertApproved(authorId, "最新-C", "2026-10-01 09:00:00");
        long newer = insertApproved(authorId, "最新-D", "2026-10-02 09:00:00");

        assertThat(recordIds(pageData("?sort=latest"))).containsExactly(newer, c, b, a);
    }

    @Test
    void hotSortsBySumThenViewThenIdDesc() throws Exception {
        long authorId = registerUser("hotauth");
        long a = insertArticle(authorId, 1L, "最热-A", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 100, 10, 5, 0, "2026-10-01 09:00:00");
        long b = insertArticle(authorId, 1L, "最热-B", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 300, 8, 7, 0, "2026-10-01 09:00:00");
        long c = insertArticle(authorId, 1L, "最热-C", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 300, 5, 10, 0, "2026-10-01 09:00:00");
        long d = insertArticle(authorId, 1L, "最热-D", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 10, 30, 20, 0, "2026-10-01 09:00:00");

        // D 热度最高；A/B/C 的 like+collect 同为 15，按 view DESC → C/B 并列，再按 id DESC → C 先。
        assertThat(recordIds(pageData("?sort=hot"))).containsExactly(d, c, b, a);
    }

    @Test
    void latestAndHotAreDistinguishable() throws Exception {
        long authorId = registerUser("sortdiff");
        long olderHot = insertArticle(authorId, 1L, "旧的爆款", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 10, 40, 30, 0, "2026-10-01 09:00:00");
        long newerCold = insertArticle(authorId, 1L, "新的冷门", "正文", "正文", null, 3, 1000,
                APPROVED, null, 0, 10, 1, 1, 0, "2026-10-05 09:00:00");

        assertThat(recordIds(pageData("?sort=latest")).get(0)).isEqualTo(newerCold);
        assertThat(recordIds(pageData("?sort=hot")).get(0)).isEqualTo(olderHot);
    }

    // ------------------------------------------------------------------ 分页

    @Test
    void defaultPageSizeIsTen() throws Exception {
        long authorId = registerUser("pageauthor");
        for (int i = 1; i <= 12; i++) {
            insertApproved(authorId, String.format("分页-默认-%02d", i), "2026-10-01 09:00:00");
        }

        JsonNode data = pageData("");
        assertThat(data.path("records").size()).isEqualTo(10);
        assertThat(data.path("total").asLong()).isEqualTo(12);
        assertThat(data.path("pages").asLong()).isEqualTo(2);
    }

    @Test
    void pageSizeIsCappedAtFifty() throws Exception {
        long authorId = registerUser("capauthor");
        for (int i = 1; i <= 55; i++) {
            insertApproved(authorId, String.format("分页-上限-%02d", i), "2026-10-01 09:00:00");
        }

        JsonNode data = pageData("?pageSize=100");
        assertThat(data.path("records").size()).isEqualTo(50);
        assertThat(data.path("total").asLong()).isEqualTo(55);
        assertThat(data.path("pages").asLong()).isEqualTo(2);
    }

    @Test
    void pageBeyondLastIsEmptyAndPagingHasNoDuplicatesOrGaps() throws Exception {
        long authorId = registerUser("unionauthor");
        for (int i = 1; i <= 12; i++) {
            insertApproved(authorId, String.format("分页-并集-%02d", i), "2026-10-01 09:00:00");
        }

        assertThat(pageData("?pageSize=10&pageNum=2").path("records").size()).isEqualTo(2);
        assertThat(pageData("?pageSize=10&pageNum=3").path("records").size()).isZero();

        List<Long> union = new ArrayList<>();
        for (int pageNum = 1; pageNum <= 3; pageNum++) {
            union.addAll(recordIds(pageData("?pageSize=5&pageNum=" + pageNum)));
        }
        Set<Long> unique = new HashSet<>(union);
        assertThat(union).hasSize(12);
        assertThat(unique).hasSize(12);
        assertThat(unique).isEqualTo(new HashSet<>(jdbc.queryForList(
                "SELECT id FROM article WHERE status = 2 AND deleted = 0", Long.class)));
    }

    // ------------------------------------------------------------ 搜索

    @Test
    void keywordMatchesTitleAndContentText() throws Exception {
        long authorId = registerUser("searchauthor");
        long byTitle = insertArticle(authorId, 1L, "Yunnan Travel", "正文", "无关正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long byText = insertArticle(authorId, 1L, "某次旅行记录", "<p>洱海边的骑行路线</p>",
                "洱海边的骑行路线", null, 3, 1000, APPROVED, null, 0, 0, 0, 0, 0,
                "2026-10-01 09:00:00");

        assertThat(recordIds(pageData("?keyword=Yunnan"))).containsExactly(byTitle);
        assertThat(recordIds(pageData("?keyword=洱海"))).containsExactly(byText);
    }

    @Test
    void keywordDoesNotSearchRichTextMarkup() throws Exception {
        long authorId = registerUser("htmlsearch");
        long article = insertArticle(authorId, 1L, "晨光记录", "<p><span>山间</span></p>",
                "清晨的空气很好", null, 3, 1000, APPROVED, null, 0, 0, 0, 0, 0,
                "2026-10-01 09:00:00");

        assertThat(pageData("?keyword=span").path("total").asLong()).isZero();
        assertThat(pageData("?keyword=山间").path("total").asLong()).isZero();
        assertThat(recordIds(pageData("?keyword=清晨"))).containsExactly(article);
    }

    @Test
    void keywordIgnoresCaseTrimsSpacesAndTruncatesOverlongInput() throws Exception {
        long authorId = registerUser("searchvariant");
        long article = insertArticle(authorId, 1L, "Yunnan Travel", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");

        assertThat(recordIds(pageData("?keyword=yunnan"))).containsExactly(article);
        assertThat(recordIds(pageData("?keyword=  yunnan  "))).containsExactly(article);

        // 空串与纯空格等于不筛选。
        assertThat(pageData("?keyword=").path("total").asLong()).isEqualTo(1);
        assertThat(pageData("?keyword=   ").path("total").asLong()).isEqualTo(1);

        // 超过 50 字符截断而不是 400：标题正好 50 个 a，关键词 60 个 a 截断后仍命中。
        long longTitle = insertArticle(authorId, 1L, "a".repeat(50), "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        ResponseEntity<String> response = getPage(null, "keyword", "a".repeat(60));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        assertThat(recordIds(body(response).path("data"))).containsExactly(longTitle);
    }

    // ------------------------------------------------------------ 筛选

    @Test
    void costRangeSupportsLowerOnlyUpperOnlyAndBoth() throws Exception {
        long authorId = registerUser("costauth");
        long low = insertCostArticle(authorId, "花费-低", 500, 1L);
        long mid = insertCostArticle(authorId, "花费-中", 1500, 1L);
        long high = insertCostArticle(authorId, "花费-高", 2500, 1L);

        assertThat(recordIds(pageData("?costMin=1000"))).containsExactlyInAnyOrder(mid, high);
        assertThat(recordIds(pageData("?costMax=2000"))).containsExactlyInAnyOrder(low, mid);
        assertThat(recordIds(pageData("?costMin=1000&costMax=2000"))).containsExactly(mid);

        assertErrorEnvelope(getPage(null, "costMin", 2000, "costMax", 1000), 400);
    }

    @Test
    void destinationAndTagFiltersNarrowResults() throws Exception {
        long authorId = registerUser("filterauth");
        long inDestination = insertCostArticle(authorId, "筛选-目的地命中", 1000, 2L);
        long otherDestination = insertCostArticle(authorId, "筛选-目的地未命中", 1000, 1L);
        long tagged = insertCostArticle(authorId, "筛选-标签命中", 1000, 1L);
        long untagged = insertCostArticle(authorId, "筛选-标签未命中", 1000, 1L);
        associateTag(tagged, 3L);

        assertThat(recordIds(pageData("?destinationId=2"))).containsExactly(inDestination)
                .doesNotContain(otherDestination);
        assertThat(recordIds(pageData("?tagId=3"))).containsExactly(tagged)
                .doesNotContain(untagged);
    }

    @Test
    void combinedFiltersRequireAllConditionsAtOnce() throws Exception {
        long authorId = registerUser("comboauth");
        long match = insertArticle(authorId, 2L, "山野徒步指南", "<p>徒步路线</p>", "山野徒步路线",
                null, 3, 1500, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        associateTag(match, 6L);

        insertArticle(authorId, 1L, "山野徒步指南-错目的地", "徒步路线", "山野徒步路线",
                null, 3, 1500, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        insertArticle(authorId, 2L, "山野徒步指南-错花费", "徒步路线", "山野徒步路线",
                null, 3, 3000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long wrongTag = insertArticle(authorId, 2L, "山野徒步指南-错标签", "徒步路线", "山野徒步路线",
                null, 3, 1500, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        associateTag(wrongTag, 2L);

        JsonNode data = pageData("?destinationId=2&tagId=6&keyword=徒步&costMin=1000&costMax=2000");
        assertThat(recordIds(data)).containsExactly(match);
    }

    @Test
    void noMatchReturnsEmptyRecordsNot404() throws Exception {
        long authorId = registerUser("emptyauth");
        insertApproved(authorId, "空态-唯一攻略", "2026-10-01 09:00:00");

        JsonNode byKeyword = pageData("?keyword=不存在的词");
        assertThat(byKeyword.path("total").asLong()).isZero();
        assertThat(byKeyword.path("records").size()).isZero();

        JsonNode byDestination = pageData("?destinationId=999999");
        assertThat(byDestination.path("total").asLong()).isZero();
        assertThat(byDestination.path("records").size()).isZero();
    }

    // ------------------------------------------------------------ 参数校验

    @Test
    void illegalParametersAreRejectedWith400Envelope() throws Exception {
        assertErrorEnvelope(getPage(null, "pageNum", 0), 400);
        assertErrorEnvelope(getPage(null, "pageSize", 0), 400);
        assertErrorEnvelope(getPage(null, "pageNum", "abc"), 400);
        assertErrorEnvelope(getPage(null, "sort", "foo"), 400);
        assertErrorEnvelope(getWithToken("/api/article/abc", null), 400);
    }

    // ------------------------------------------------------------ 工具

    private long insertCostArticle(long authorId, String title, int cost, Long destinationId) {
        return insertArticle(authorId, destinationId, title, "正文", "正文", null,
                3, cost, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
    }

    private JsonNode pageData(String query) throws Exception {
        ResponseEntity<String> response = getPage(null, queryParams(query));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> getPage(String token, Object... keyValues) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/api/article/page");
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            builder.queryParam((String) keyValues[i], keyValues[i + 1]);
        }
        URI uri = builder.build().encode().toUri();
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    /** 把 "?a=1&b=2" 拆成 key/value 交替数组，便于复用 getPage。 */
    private Object[] queryParams(String query) {
        if (query == null || query.isEmpty() || "?".equals(query)) {
            return new Object[0];
        }
        String raw = query.startsWith("?") ? query.substring(1) : query;
        List<Object> params = new ArrayList<>();
        for (String pair : raw.split("&", -1)) {
            int eq = pair.indexOf('=');
            params.add(eq < 0 ? pair : pair.substring(0, eq));
            params.add(eq < 0 ? "" : pair.substring(eq + 1));
        }
        return params.toArray();
    }

    private List<Long> recordIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }
}
