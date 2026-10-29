package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

class DestinationApiTest extends IntegrationTestBase {

    @Test
    void listReturnsNonDeletedDestinationsOrderedBySortThenId() throws Exception {
        // 造一条 sort 最小的目的地，验证排序确实生效（并列时 id ASC 由 DB 对照断言覆盖）。
        jdbc.update("INSERT INTO destination (name, cover_img, intro, sort, deleted)"
                + " VALUES (?, ?, ?, ?, 0)", "测试目的地-排序首位", null, "排序专用", 0);

        ResponseEntity<String> response = getWithToken("/api/destination/list", null);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);

        List<Long> expectedIds = jdbc.queryForList(
                "SELECT id FROM destination WHERE deleted = 0 ORDER BY sort ASC, id ASC", Long.class);
        List<Long> actualIds = streamIds(body(response).path("data"));
        assertThat(actualIds).isEqualTo(expectedIds);
        assertThat(actualIds).isNotEmpty();

        JsonNode first = body(response).path("data").get(0);
        assertThat(first.has("id")).isTrue();
        assertThat(first.has("name")).isTrue();
    }

    @Test
    void detailReturnsDocumentedFields() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/destination/1", null);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);

        JsonNode data = body(response).path("data");
        assertThat(data.path("id").asLong()).isEqualTo(1L);
        assertThat(data.path("name").asText()).isEqualTo("三亚");
        assertThat(data.path("coverImg").isNull()).isTrue();
        assertThat(data.path("intro").asText()).isNotBlank();
    }

    @Test
    void missingOrDeletedDestinationIs404() throws Exception {
        assertErrorEnvelope(getWithToken("/api/destination/999999", null), 404);

        jdbc.update("INSERT INTO destination (name, cover_img, intro, sort, deleted)"
                + " VALUES (?, NULL, ?, 999, 0)", "测试目的地-已删", "已删");
        Long deletedId = jdbc.queryForObject("SELECT MAX(id) FROM destination", Long.class);
        jdbc.update("UPDATE destination SET deleted = 1 WHERE id = ?", deletedId);

        assertErrorEnvelope(getWithToken("/api/destination/" + deletedId, null), 404);
        assertThat(streamIds(body(getWithToken("/api/destination/list", null)).path("data")))
                .doesNotContain(deletedId);
    }

    private List<Long> streamIds(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        array.forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }
}
