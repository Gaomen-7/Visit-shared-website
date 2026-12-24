package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 轮播图模块集成测试：权限边界、目标选择器校验、排序与启停同步首页、不按目标可见性过滤
 * （GDD FR-ADMIN-CAR-01 / FR-HOME-01 / 方案 §8.4）。
 */
class CarouselApiTest extends IntegrationTestBase {

    @Test
    void permissionBoundaries() throws Exception {
        String admin = adminToken();
        long dstId = createDestination(admin, "{\"name\":\"三亚\"}");
        long carouselId = createCarousel(admin, carouselJson("/uploads/b1.jpg", "DESTINATION", dstId, null, null));
        String userToken = registerAndLogin("caruser", "123456");

        assertErrorEnvelope(getWithToken("/api/admin/carousel/page", null), 401);
        assertErrorEnvelope(postJson("/api/admin/carousel", "{}", null), 401);
        assertErrorEnvelope(getWithToken("/api/admin/carousel/page", userToken), 403);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/b2.jpg", "DESTINATION", dstId, null, null), userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/carousel/" + carouselId,
                carouselJson("/uploads/b2.jpg", "DESTINATION", dstId, null, null), userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/carousel/" + carouselId + "/status",
                "{\"status\":0}", userToken), 403);
        assertErrorEnvelope(deleteCarousel(userToken, carouselId), 403);

        // 首页轮播为公开档
        assertThat(getWithToken("/api/home/carousel", null).getStatusCodeValue()).isEqualTo(200);
    }

    @Test
    void targetSelectorValidation() throws Exception {
        String admin = adminToken();
        long dstId = createDestination(admin, "{\"name\":\"青岛\"}");
        jdbc.update("INSERT INTO article (id, user_id, destination_id, title, status, deleted) "
                + "VALUES (8101, 1, ?, '草稿攻略', 0, 0)", dstId);
        jdbc.update("INSERT INTO article (id, user_id, destination_id, title, status, deleted) "
                + "VALUES (8102, 1, ?, '已删攻略', 2, 1)", dstId);

        // 合法：ARTICLE 与 DESTINATION 各一条；缺省 sort=0 / status=1
        ResponseEntity<String> created = postJson("/api/admin/carousel",
                carouselJson("/uploads/a.jpg", "ARTICLE", 8101L, null, null), admin);
        assertThat(created.getStatusCodeValue()).isEqualTo(200);
        JsonNode first = body(created).path("data");
        assertThat(first.path("sort").asInt()).isZero();
        assertThat(first.path("status").asInt()).isEqualTo(1);
        assertThat(first.path("createTime").asText()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(first.path("updateTime").asText()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(postJson("/api/admin/carousel",
                carouselJson("/uploads/b.jpg", "DESTINATION", dstId, 0, 1), admin)
                .getStatusCodeValue()).isEqualTo(200);

        // 非法 targetType：自由外链 / 未知枚举 → 400
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "LINK", dstId, null, null), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "https://evil.example", dstId, null, null), admin), 400);

        // 目标不存在 / 已逻辑删 / 非正整数 → 400
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "ARTICLE", 999999L, null, null), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "DESTINATION", 999999L, null, null), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "ARTICLE", 8102L, null, null), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "DESTINATION", 0L, null, null), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "DESTINATION", -1L, null, null), admin), 400);

        // imgUrl 必须为 /uploads/ 相对路径
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("https://evil.example/x.jpg", "DESTINATION", dstId, null, null), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/other/x.jpg", "DESTINATION", dstId, null, null), admin), 400);

        // status 只能为 0 / 1
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "DESTINATION", dstId, null, 2), admin), 400);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson("/uploads/x.jpg", "DESTINATION", dstId, null, -1), admin), 400);

        // 修改时同样校验目标存在性
        long id = first.path("id").asLong();
        assertErrorEnvelope(putJson("/api/admin/carousel/" + id,
                carouselJson("/uploads/x.jpg", "ARTICLE", 999999L, null, null), admin), 400);
        assertErrorEnvelope(putJson("/api/admin/carousel/999999",
                carouselJson("/uploads/x.jpg", "DESTINATION", dstId, null, null), admin), 404);
    }

    @Test
    void sortAndStatusToggleReflectedInHomeCarousel() throws Exception {
        String admin = adminToken();
        long dstId = createDestination(admin, "{\"name\":\"成都\"}");

        long c1 = createCarousel(admin, carouselJson("/uploads/b1.jpg", "DESTINATION", dstId, 2, 1));
        long c2 = createCarousel(admin, carouselJson("/uploads/b2.jpg", "DESTINATION", dstId, 0, 1));
        long c3 = createCarousel(admin, carouselJson("/uploads/b3.jpg", "DESTINATION", dstId, 1, 0));

        // 首页只返回启用项，sort ASC, id ASC
        JsonNode home = body(getWithToken("/api/home/carousel", null)).path("data");
        assertThat(home).hasSize(2);
        assertThat(home.get(0).path("imgUrl").asText()).isEqualTo("/uploads/b2.jpg");
        assertThat(home.get(0).path("targetType").asText()).isEqualTo("DESTINATION");
        assertThat(home.get(0).path("targetId").asLong()).isEqualTo(dstId);
        assertThat(home.get(0).size()).isEqualTo(3);
        assertThat(home.get(1).path("imgUrl").asText()).isEqualTo("/uploads/b1.jpg");

        // 后台分页：默认 sort ASC, id ASC；status 过滤；非法 status → 400
        JsonNode page = body(getWithToken("/api/admin/carousel/page", admin)).path("data");
        assertThat(page.path("total").asLong()).isEqualTo(3);
        assertThat(page.path("records").get(0).path("imgUrl").asText()).isEqualTo("/uploads/b2.jpg");
        assertThat(page.path("records").get(1).path("imgUrl").asText()).isEqualTo("/uploads/b3.jpg");
        assertThat(page.path("records").get(2).path("imgUrl").asText()).isEqualTo("/uploads/b1.jpg");
        JsonNode disabled = body(getWithToken("/api/admin/carousel/page?status=0", admin)).path("data");
        assertThat(disabled.path("total").asLong()).isEqualTo(1);
        assertThat(disabled.path("records").get(0).path("id").asLong()).isEqualTo(c3);
        assertErrorEnvelope(getWithToken("/api/admin/carousel/page?status=2", admin), 400);
        assertErrorEnvelope(getWithToken("/api/admin/carousel/page?status=abc", admin), 400);

        // 启用 c3 → 首页按 sort 插入中间
        assertThat(putJson("/api/admin/carousel/" + c3 + "/status", "{\"status\":1}", admin)
                .getStatusCodeValue()).isEqualTo(200);
        JsonNode homeAfterEnable = body(getWithToken("/api/home/carousel", null)).path("data");
        assertThat(homeAfterEnable).hasSize(3);
        assertThat(homeAfterEnable.get(0).path("imgUrl").asText()).isEqualTo("/uploads/b2.jpg");
        assertThat(homeAfterEnable.get(1).path("imgUrl").asText()).isEqualTo("/uploads/b3.jpg");
        assertThat(homeAfterEnable.get(2).path("imgUrl").asText()).isEqualTo("/uploads/b1.jpg");

        // 停用 c2 → 首页移除
        assertThat(putJson("/api/admin/carousel/" + c2 + "/status", "{\"status\":0}", admin)
                .getStatusCodeValue()).isEqualTo(200);
        JsonNode homeAfterDisable = body(getWithToken("/api/home/carousel", null)).path("data");
        assertThat(homeAfterDisable).hasSize(2);
        assertThat(homeAfterDisable.get(0).path("imgUrl").asText()).isEqualTo("/uploads/b3.jpg");
        assertThat(homeAfterDisable.get(1).path("imgUrl").asText()).isEqualTo("/uploads/b1.jpg");

        // 状态切换失败路径
        assertErrorEnvelope(putJson("/api/admin/carousel/" + c3 + "/status", "{\"status\":2}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/carousel/" + c3 + "/status", "{}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/carousel/999999/status", "{\"status\":1}", admin), 404);

        // 修改排序后首页同步生效
        ResponseEntity<String> updated = putJson("/api/admin/carousel/" + c1,
                carouselJson("/uploads/b1.jpg", "DESTINATION", dstId, -1, 1), admin);
        assertThat(updated.getStatusCodeValue()).isEqualTo(200);
        JsonNode homeAfterSort = body(getWithToken("/api/home/carousel", null)).path("data");
        assertThat(homeAfterSort.get(0).path("imgUrl").asText()).isEqualTo("/uploads/b1.jpg");

        // 逻辑删除 → 首页与后台均消失，再删 404
        assertThat(deleteCarousel(admin, c1).getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(deleteCarousel(admin, c1), 404);
        JsonNode homeAfterDelete = body(getWithToken("/api/home/carousel", null)).path("data");
        assertThat(homeAfterDelete).hasSize(1);
        assertThat(homeAfterDelete.get(0).path("imgUrl").asText()).isEqualTo("/uploads/b3.jpg");
        assertThat(jdbc.queryForObject("SELECT deleted FROM carousel WHERE id = ?", Integer.class, c1))
                .isEqualTo(1);
    }

    @Test
    void homeCarouselDoesNotFilterTargetVisibility() throws Exception {
        String admin = adminToken();
        // 驳回态（非通过）但未删除的攻略：配置存在且启用时首页轮播仍返回（方案 §8.4 定案）
        jdbc.update("INSERT INTO article (id, user_id, title, status, deleted) "
                + "VALUES (8201, 1, '被驳回攻略', 3, 0)");
        createCarousel(admin, carouselJson("/uploads/rejected.jpg", "ARTICLE", 8201L, 0, 1));

        JsonNode home = body(getWithToken("/api/home/carousel", null)).path("data");
        assertThat(home).hasSize(1);
        assertThat(home.get(0).path("targetType").asText()).isEqualTo("ARTICLE");
        assertThat(home.get(0).path("targetId").asLong()).isEqualTo(8201L);
    }

    private long createDestination(String token, String json) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/destination", json, token);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private long createCarousel(String token, String json) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/carousel", json, token);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private ResponseEntity<String> deleteCarousel(String token, long id) {
        return rest.exchange("/api/admin/carousel/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(token)), String.class);
    }

    private String carouselJson(String imgUrl, String targetType, Long targetId, Integer sort, Integer status) {
        StringBuilder sb = new StringBuilder("{\"imgUrl\":\"").append(imgUrl)
                .append("\",\"targetType\":\"").append(targetType)
                .append("\",\"targetId\":").append(targetId);
        if (sort != null) {
            sb.append(",\"sort\":").append(sort);
        }
        if (status != null) {
            sb.append(",\"status\":").append(status);
        }
        return sb.append("}").toString();
    }
}