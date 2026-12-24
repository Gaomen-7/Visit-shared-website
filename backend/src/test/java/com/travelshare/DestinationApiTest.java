package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 目的地模块集成测试：权限边界、CRUD、重名、排序、删除保护（GDD FR-ADMIN-DST-01 / 方案 §8.4）。
 */
class DestinationApiTest extends IntegrationTestBase {

    @Test
    void permissionBoundaries() throws Exception {
        String admin = adminToken();
        long id = createDestination(admin, "{\"name\":\"三亚\"}");
        String userToken = registerAndLogin("dstuser", "123456");

        assertErrorEnvelope(getWithToken("/api/admin/destination/page", null), 401);
        assertErrorEnvelope(postJson("/api/admin/destination", "{\"name\":\"x\"}", null), 401);
        assertErrorEnvelope(getWithToken("/api/admin/destination/page", userToken), 403);
        assertErrorEnvelope(postJson("/api/admin/destination", "{\"name\":\"x\"}", userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/destination/" + id, "{\"name\":\"x\"}", userToken), 403);
        assertErrorEnvelope(deleteDestination(userToken, id), 403);

        assertThat(getWithToken("/api/destination/list", null).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken("/api/destination/" + id, null).getStatusCodeValue()).isEqualTo(200);
    }

    @Test
    void crudOrderingAndDuplicateName() throws Exception {
        String admin = adminToken();
        long idB = createDestination(admin,
                "{\"name\":\"B\",\"sort\":1,\"coverImg\":\"/uploads/a.jpg\",\"intro\":\"简介B\"}");
        long idA = createDestination(admin, "{\"name\":\"A\",\"sort\":0}");
        long idC = createDestination(admin, "{\"name\":\"C\",\"sort\":0}");

        // 重名（trim 后同名）→ 400
        assertErrorEnvelope(postJson("/api/admin/destination", "{\"name\":\" A \"}", admin), 400);

        // 选项列表：sort ASC, id ASC；data 直接为数组，最小字段集 {id, name}
        ResponseEntity<String> list = getWithToken("/api/destination/list", null);
        assertThat(list.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(list).path("data");
        assertThat(data.isArray()).isTrue();
        assertThat(data).hasSize(3);
        assertThat(data.get(0).path("name").asText()).isEqualTo("A");
        assertThat(data.get(0).path("id").asLong()).isEqualTo(idA);
        assertThat(data.get(1).path("name").asText()).isEqualTo("C");
        assertThat(data.get(1).path("id").asLong()).isEqualTo(idC);
        assertThat(data.get(2).path("name").asText()).isEqualTo("B");
        assertThat(data.get(0).size()).isEqualTo(2);

        // 详情：{id, name, coverImg, intro}
        JsonNode detail = body(getWithToken("/api/destination/" + idB, null)).path("data");
        assertThat(detail.path("id").asLong()).isEqualTo(idB);
        assertThat(detail.path("name").asText()).isEqualTo("B");
        assertThat(detail.path("coverImg").asText()).isEqualTo("/uploads/a.jpg");
        assertThat(detail.path("intro").asText()).isEqualTo("简介B");

        // 后台分页：sort ASC, id ASC
        JsonNode page = body(getWithToken("/api/admin/destination/page?pageNum=1&pageSize=10", admin)).path("data");
        assertThat(page.path("total").asLong()).isEqualTo(3);
        assertThat(page.path("records").get(0).path("name").asText()).isEqualTo("A");
        assertThat(page.path("records").get(1).path("name").asText()).isEqualTo("C");
        assertThat(page.path("records").get(2).path("name").asText()).isEqualTo("B");

        // keyword 按 name LIKE
        JsonNode filtered = body(getWithToken("/api/admin/destination/page?keyword=B", admin)).path("data");
        assertThat(filtered.path("total").asLong()).isEqualTo(1);
        assertThat(filtered.path("records").get(0).path("name").asText()).isEqualTo("B");

        // 修改：改名校验排除自身；改到他人名称 → 400
        ResponseEntity<String> updated = putJson("/api/admin/destination/" + idB,
                "{\"name\":\"B2\",\"sort\":-1,\"intro\":\"新简介\"}", admin);
        assertThat(updated.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(updated).path("data").path("name").asText()).isEqualTo("B2");
        assertThat(body(updated).path("data").path("sort").asInt()).isEqualTo(-1);
        assertThat(putJson("/api/admin/destination/" + idB, "{\"name\":\"B2\"}", admin)
                .getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(putJson("/api/admin/destination/" + idB, "{\"name\":\"A\"}", admin), 400);

        // 不存在 / 已删 → 404
        assertErrorEnvelope(putJson("/api/admin/destination/999999", "{\"name\":\"Z\"}", admin), 404);
        assertErrorEnvelope(deleteDestination(admin, 999999), 404);
        assertErrorEnvelope(getWithToken("/api/destination/999999", null), 404);
    }

    @Test
    void invalidInputIsRejectedWith400() throws Exception {
        String admin = adminToken();

        assertErrorEnvelope(postJson("/api/admin/destination", "{\"name\":\"   \"}", admin), 400);
        assertErrorEnvelope(postJson("/api/admin/destination",
                "{\"name\":\"" + "x".repeat(51) + "\"}", admin), 400);
        assertErrorEnvelope(postJson("/api/admin/destination",
                "{\"name\":\"ok\",\"coverImg\":\"https://evil.example/a.png\"}", admin), 400);
        assertErrorEnvelope(postJson("/api/admin/destination",
                "{\"name\":\"ok\",\"coverImg\":\"/other/a.png\"}", admin), 400);
        assertErrorEnvelope(postJson("/api/admin/destination",
                "{\"name\":\"ok\",\"intro\":\"" + "i".repeat(501) + "\"}", admin), 400);

        // trim 后 50 字符合法，落库为 trim 后的值
        String name50 = "n".repeat(50);
        ResponseEntity<String> ok = postJson("/api/admin/destination",
                "{\"name\":\"  " + name50 + "  \"}", admin);
        assertThat(ok.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(ok).path("data").path("name").asText()).isEqualTo(name50);
    }

    @Test
    void deleteIsBlockedWhileActiveArticlesExist() throws Exception {
        String admin = adminToken();
        long dstId = createDestination(admin, "{\"name\":\"桂林\"}");
        jdbc.update("INSERT INTO article (user_id, destination_id, title, status, deleted) "
                + "VALUES (1, ?, '攻略一', 2, 0)", dstId);

        ResponseEntity<String> blocked = deleteDestination(admin, dstId);
        assertErrorEnvelope(blocked, 400);
        assertThat(body(blocked).path("message").asText()).contains("攻略");
        assertThat(getWithToken("/api/destination/" + dstId, null).getStatusCodeValue()).isEqualTo(200);

        // 关联攻略逻辑删除后，目的地可删
        jdbc.update("UPDATE article SET deleted = 1 WHERE destination_id = ?", dstId);
        assertThat(deleteDestination(admin, dstId).getStatusCodeValue()).isEqualTo(200);

        assertErrorEnvelope(getWithToken("/api/destination/" + dstId, null), 404);
        assertThat(body(getWithToken("/api/destination/list", null)).path("data").size()).isZero();
        assertThat(jdbc.queryForObject("SELECT deleted FROM destination WHERE id = ?", Integer.class, dstId))
                .isEqualTo(1);
    }

    private long createDestination(String token, String json) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/destination", json, token);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private ResponseEntity<String> deleteDestination(String token, long id) {
        return rest.exchange("/api/admin/destination/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(token)), String.class);
    }
}