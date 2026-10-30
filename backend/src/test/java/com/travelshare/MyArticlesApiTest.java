package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 04：我的发布。
 * 仅本人数据、update_time DESC 与 id DESC、状态 chip、十字段、逻辑删不出现、登录档。
 */
class MyArticlesApiTest extends ArticleTestSupport {

    @Test
    void onlyOwnArticlesAppearWithDocumentedTenFields() throws Exception {
        long owner = registerWithToken("mineowner");
        long other = registerWithToken("mineother");
        long withCover = insertArticle(owner, 1L, "我有封面", "正文", "正文", "/uploads/a.png",
                3, 1000, APPROVED, null, 0, 10, 2, 1, 0, "2026-10-01 09:00:00");
        long withoutCover = insertArticle(owner, 1L, "我没封面", "正文", "正文", null,
                3, 1000, DRAFT, null, 0, 0, 0, 0, 0, "2026-10-02 09:00:00");
        insertArticle(other, 1L, "他人的攻略", "正文", "正文", "/uploads/b.png",
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-03 09:00:00");

        JsonNode data = minePage(owner, "");
        assertThat(data.path("total").asLong()).isEqualTo(2);
        List<Long> ids = recordIds(data);
        assertThat(ids).containsExactlyInAnyOrder(withCover, withoutCover);

        JsonNode card = data.path("records").get(0);
        for (String field : List.of("id", "title", "coverImg", "status", "rejectReason", "updateTime",
                "viewCount", "likeCount", "collectCount", "commentCount")) {
            assertThat(card.has(field)).as("字段 %s", field).isTrue();
        }
        JsonNode noCover = findById(data, withoutCover);
        assertThat(noCover.path("coverImg").isNull()).isTrue();
        assertThat(noCover.path("rejectReason").isNull()).isTrue();
    }

    @Test
    void sortsByUpdateTimeThenIdDesc() throws Exception {
        long owner = registerWithToken("minesort");
        long a = insertWithUpdateTime(owner, "同时间-A", DRAFT, "2026-10-01 09:00:00");
        long b = insertWithUpdateTime(owner, "同时间-B", DRAFT, "2026-10-01 09:00:00");
        long c = insertWithUpdateTime(owner, "同时间-C", DRAFT, "2026-10-01 09:00:00");
        long newer = insertWithUpdateTime(owner, "更新时间更新", DRAFT, "2026-10-05 09:00:00");

        assertThat(recordIds(minePage(owner, ""))).containsExactly(newer, c, b, a);
    }

    @Test
    void statusChipFiltersAndInvalidValuesAreRejected() throws Exception {
        long owner = registerWithToken("minefilter");
        long draft = insertWithStatus3(owner, "筛选-草稿", DRAFT, null);
        long pending = insertWithStatus3(owner, "筛选-待审", PENDING, null);
        long approved = insertWithStatus3(owner, "筛选-通过", APPROVED, null);
        long rejected = insertWithStatus3(owner, "筛选-驳回", REJECTED, "请补充目的地");
        long off = insertWithStatus3(owner, "筛选-下架", OFF, "含广告");

        assertThat(recordIds(minePage(owner, "?status=1"))).containsExactly(pending);
        assertThat(recordIds(minePage(owner, "?status=3"))).containsExactly(rejected);
        assertThat(recordIds(minePage(owner, "?status=4"))).containsExactly(off);
        assertThat(recordIds(minePage(owner, ""))).containsExactlyInAnyOrder(
                draft, pending, approved, rejected, off);

        JsonNode rejectedCard = findById(minePage(owner, "?status=3"), rejected);
        assertThat(rejectedCard.path("rejectReason").asText()).isEqualTo("请补充目的地");
        JsonNode offCard = findById(minePage(owner, "?status=4"), off);
        assertThat(offCard.path("rejectReason").asText()).isEqualTo("含广告");

        assertErrorEnvelope(mineGet(owner, "?status=9"), 400);
        assertErrorEnvelope(mineGet(owner, "?status=-1"), 400);
        assertErrorEnvelope(mineGet(owner, "?pageNum=0"), 400);
    }

    @Test
    void paginationBaselineAndDeletedRowsStayHidden() throws Exception {
        long owner = registerWithToken("minepaging");
        for (int i = 1; i <= 12; i++) {
            insertWithUpdateTime(owner, String.format("我的分页-%02d", i), DRAFT,
                    "2026-10-01 09:00:00");
        }
        long deleted = insertArticle(owner, 1L, "已删旧稿", "正文", "正文", null,
                3, 1000, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        JsonNode data = minePage(owner, "");
        assertThat(data.path("records").size()).isEqualTo(10);
        assertThat(data.path("total").asLong()).isEqualTo(12);
        assertThat(data.path("pages").asLong()).isEqualTo(2);
        assertThat(recordIds(data)).doesNotContain(deleted);

        assertThat(minePage(owner, "?pageSize=100").path("records").size()).isEqualTo(12);
        assertThat(minePage(owner, "?pageNum=2").path("records").size()).isEqualTo(2);
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        assertErrorEnvelope(getWithToken("/api/user/article/page", null), 401);
    }

    // ------------------------------------------------------------------- 工具

    private long insertWithStatus3(long owner, String title, int status, String reason) {
        return insertArticle(owner, 1L, title, "正文", "正文", "/uploads/c.png",
                3, 1000, status, reason, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
    }

    private long insertWithUpdateTime(long owner, String title, int status, String updateTime) {
        long id = insertArticle(owner, 1L, title, "正文", "正文", "/uploads/c.png",
                3, 1000, status, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        jdbc.update("UPDATE article SET update_time = ? WHERE id = ?", updateTime, id);
        return id;
    }

    private JsonNode minePage(long userId, String query) throws Exception {
        ResponseEntity<String> response = mineGet(userId, query);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> mineGet(long userId, String query) throws Exception {
        String normalized = query != null && query.startsWith("?") ? query.substring(1) : query;
        URI uri = UriComponentsBuilder.fromPath("/api/user/article/page")
                .query(normalized).build().encode().toUri();
        String token = tokenOf(userId);
        return rest.exchange(uri, HttpMethod.GET, new HttpEntity<>(bearerHeaders(token)), String.class);
    }

    private List<Long> recordIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }

    private JsonNode findById(JsonNode data, long id) {
        for (JsonNode node : data.path("records")) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        throw new AssertionError("记录中不存在 id " + id);
    }
}
