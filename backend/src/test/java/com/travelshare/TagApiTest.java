package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 标签模块集成测试：权限边界、CRUD、重名、逻辑删后可重建、历史 article_tag 留库（GDD FR-ADMIN-TAG-01）。
 */
class TagApiTest extends IntegrationTestBase {

    @Test
    void permissionBoundaries() throws Exception {
        String admin = adminToken();
        long id = createTag(admin, "{\"name\":\"海岛\"}");
        String userToken = registerAndLogin("taguser", "123456");

        assertErrorEnvelope(getWithToken("/api/admin/tag/page", null), 401);
        assertErrorEnvelope(postJson("/api/admin/tag", "{\"name\":\"x\"}", null), 401);
        assertErrorEnvelope(getWithToken("/api/admin/tag/page", userToken), 403);
        assertErrorEnvelope(postJson("/api/admin/tag", "{\"name\":\"x\"}", userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/tag/" + id, "{\"name\":\"x\"}", userToken), 403);
        assertErrorEnvelope(deleteTag(userToken, id), 403);

        assertThat(getWithToken("/api/tag/list", null).getStatusCodeValue()).isEqualTo(200);
    }

    @Test
    void crudDuplicateAndLogicalDelete() throws Exception {
        String admin = adminToken();
        long id1 = createTag(admin, "{\"name\":\"海岛\"}");
        long id2 = createTag(admin, "{\"name\":\" 美食 \"}");

        assertErrorEnvelope(postJson("/api/admin/tag", "{\"name\":\" 海岛 \"}", admin), 400);

        // 选项列表：id ASC，最小字段集 {id, name}
        ResponseEntity<String> list = getWithToken("/api/tag/list", null);
        JsonNode data = body(list).path("data");
        assertThat(data.isArray()).isTrue();
        assertThat(data).hasSize(2);
        assertThat(data.get(0).path("id").asLong()).isEqualTo(id1);
        assertThat(data.get(0).path("name").asText()).isEqualTo("海岛");
        assertThat(data.get(1).path("id").asLong()).isEqualTo(id2);
        assertThat(data.get(1).path("name").asText()).isEqualTo("美食");
        assertThat(data.get(0).size()).isEqualTo(2);

        // 后台分页：id DESC + keyword
        JsonNode page = body(getWithToken("/api/admin/tag/page", admin)).path("data");
        assertThat(page.path("total").asLong()).isEqualTo(2);
        assertThat(page.path("records").get(0).path("name").asText()).isEqualTo("美食");
        assertThat(page.path("records").get(1).path("name").asText()).isEqualTo("海岛");
        JsonNode filtered = body(getWithToken("/api/admin/tag/page?keyword=海", admin)).path("data");
        assertThat(filtered.path("total").asLong()).isEqualTo(1);

        // 修改：排除自身判重；改到他人名称 → 400
        assertThat(putJson("/api/admin/tag/" + id1, "{\"name\":\"海岛\"}", admin)
                .getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(putJson("/api/admin/tag/" + id1, "{\"name\":\"美食\"}", admin), 400);

        // 入参校验
        assertErrorEnvelope(postJson("/api/admin/tag", "{\"name\":\"   \"}", admin), 400);
        assertErrorEnvelope(postJson("/api/admin/tag", "{\"name\":\"" + "x".repeat(31) + "\"}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/tag/999999", "{\"name\":\"Z\"}", admin), 404);
        assertErrorEnvelope(deleteTag(admin, 999999), 404);

        // 逻辑删后从列表消失，允许重建同名（新 id）
        assertThat(deleteTag(admin, id1).getStatusCodeValue()).isEqualTo(200);
        JsonNode afterDelete = body(getWithToken("/api/tag/list", null)).path("data");
        assertThat(afterDelete).hasSize(1);
        assertThat(afterDelete.get(0).path("name").asText()).isEqualTo("美食");
        assertThat(jdbc.queryForObject("SELECT deleted FROM tag WHERE id = ?", Integer.class, id1))
                .isEqualTo(1);

        long recreatedId = createTag(admin, "{\"name\":\"海岛\"}");
        assertThat(recreatedId).isNotEqualTo(id1);
        JsonNode afterRecreate = body(getWithToken("/api/tag/list", null)).path("data");
        assertThat(afterRecreate).hasSize(2);
        assertThat(afterRecreate.get(0).path("id").asLong()).isEqualTo(id2);
        assertThat(afterRecreate.get(1).path("id").asLong()).isEqualTo(recreatedId);
    }

    @Test
    void deletingTagKeepsHistoricalArticleTagRows() throws Exception {
        String admin = adminToken();
        long tagId = createTag(admin, "{\"name\":\"历史标签\"}");
        jdbc.update("INSERT INTO article (id, user_id, title, status, deleted) "
                + "VALUES (9001, 1, '旧攻略', 2, 0)");
        jdbc.update("INSERT INTO article_tag (article_id, tag_id) VALUES (9001, ?)", tagId);

        assertThat(deleteTag(admin, tagId).getStatusCodeValue()).isEqualTo(200);

        assertThat(jdbc.queryForObject("SELECT deleted FROM tag WHERE id = ?", Integer.class, tagId))
                .isEqualTo(1);
        Integer relations = jdbc.queryForObject(
                "SELECT COUNT(*) FROM article_tag WHERE article_id = 9001 AND tag_id = ?",
                Integer.class, tagId);
        assertThat(relations).isEqualTo(1);
    }

    private long createTag(String token, String json) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/tag", json, token);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private ResponseEntity<String> deleteTag(String token, long id) {
        return rest.exchange("/api/admin/tag/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(token)), String.class);
    }
}