package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

class TagApiTest extends IntegrationTestBase {

    @Test
    void listReturnsNonDeletedTagsOrderedById() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/tag/list", null);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);

        List<Long> expectedIds = jdbc.queryForList(
                "SELECT id FROM tag WHERE deleted = 0 ORDER BY id ASC", Long.class);
        List<Long> actualIds = new ArrayList<>();
        body(response).path("data").forEach(node -> actualIds.add(node.path("id").asLong()));
        assertThat(actualIds).isEqualTo(expectedIds);
        assertThat(actualIds).isNotEmpty();

        JsonNode first = body(response).path("data").get(0);
        assertThat(first.path("name").asText()).isNotBlank();
    }
}
