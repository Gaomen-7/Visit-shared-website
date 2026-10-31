package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 07：后台轮播管理（H1）——全量列表、新增、编辑（排序 / 启停 / 换目标）、逻辑删。
 *
 * <p>接缝只有 HTTP：真启动应用 + 真 MySQL 测试库 + TestRestTemplate。
 * JDBC 只做造数（攻略 / 已删目的地夹具）与终态核对（列值、逻辑删旗标）。
 * 目标校验覆盖「指向不存在 / 已逻辑删对象 → 400」；跳转目标选择器的候选范围
 * （前台可见攻略、未删目的地）由既有公开读路径的测试保证，这里不重复。
 */
class CarouselManagementApiTest extends ArticleTestSupport {

    // --------------------------------------------- 全量列表 / 新增 / 目标名称解析

    /** 新增两种 target_type 的轮播：行含解析后的目标名称；全量列表含停用项并按 sort 升序。 */
    @Test
    void createdCarouselRowsCarryResolvedTargetNamesAndFullListSorts() throws Exception {
        long author = registerUser("carousel_author");
        long articleId = insertApproved(author, "轮播目标攻略", "2026-10-01 09:00:00");

        JsonNode articleCarousel = createCarousel(null, "ARTICLE", articleId, 10, 1);
        assertThat(articleCarousel.path("imgUrl").isNull()).isTrue();
        assertThat(articleCarousel.path("targetType").asText()).isEqualTo("ARTICLE");
        assertThat(articleCarousel.path("targetId").asLong()).isEqualTo(articleId);
        assertThat(articleCarousel.path("targetName").asText()).isEqualTo("轮播目标攻略");
        assertThat(articleCarousel.path("sort").asInt()).isEqualTo(10);
        assertThat(articleCarousel.path("status").asInt()).isEqualTo(1);
        assertThat(articleCarousel.path("deleted").asInt()).isZero();
        assertThat(articleCarousel.path("createTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");

        // 自造目的地作为第二种 target_type；此条停用，仍留在后台全量列表。
        long destinationId = insertDestination("轮播目标目的地");
        JsonNode destinationCarousel = createCarousel(null, "DESTINATION", destinationId, 20, 0);
        assertThat(destinationCarousel.path("targetName").asText()).isEqualTo("轮播目标目的地");
        assertThat(destinationCarousel.path("status").asInt()).isZero();

        // 库内真实列值。
        assertThat(jdbc.queryForObject(
                "SELECT target_type FROM carousel WHERE id = ?", String.class,
                articleCarousel.path("id").asLong())).isEqualTo("ARTICLE");
        assertThat(jdbc.queryForObject(
                "SELECT status FROM carousel WHERE id = ?", Integer.class,
                destinationCarousel.path("id").asLong())).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT img_url FROM carousel WHERE id = ?", String.class,
                articleCarousel.path("id").asLong())).isNull();

        // 全量列表：两条都在（含停用），按 sort ASC、并列 id ASC。
        JsonNode list = adminCarouselList();
        assertThat(list.size()).isEqualTo(2);
        List<Integer> sorts = new ArrayList<>();
        list.forEach(node -> sorts.add(node.path("sort").asInt()));
        assertThat(sorts).isSorted();
        assertThat(findById(list, articleCarousel.path("id").asLong()).path("targetName").asText())
                .isEqualTo("轮播目标攻略");
        assertThat(findById(list, destinationCarousel.path("id").asLong()).path("status").asInt()).isZero();
        assertThat(findById(list, destinationCarousel.path("id").asLong()).path("targetName").asText())
                .isEqualTo("轮播目标目的地");
    }

    // -------------------------------------------------------------- 编辑 / 启停

    /** 编辑整体覆盖图片、目标、排序与启用状态；改目标后目标名称同步解析。 */
    @Test
    void editUpdatesAllFieldsAndToggleStatusTakesEffect() throws Exception {
        long author = registerUser("carousel_edit_author");
        long articleId = insertApproved(author, "编辑前目标攻略", "2026-10-01 09:00:00");
        long id = createCarousel(null, "ARTICLE", articleId, 50, 1).path("id").asLong();

        // 换成未删目的地目标，同时改排序、图片、停用。
        long destinationId = insertDestination("编辑目标目的地");
        JsonNode updated = updateCarousel(id, "/uploads/banner.png", "DESTINATION", destinationId, 7, 0);
        assertThat(updated.path("imgUrl").asText()).isEqualTo("/uploads/banner.png");
        assertThat(updated.path("targetType").asText()).isEqualTo("DESTINATION");
        assertThat(updated.path("targetId").asLong()).isEqualTo(destinationId);
        assertThat(updated.path("targetName").asText()).isEqualTo("编辑目标目的地");
        assertThat(updated.path("sort").asInt()).isEqualTo(7);
        assertThat(updated.path("status").asInt()).isZero();

        assertThat(jdbc.queryForObject("SELECT img_url FROM carousel WHERE id = ?", String.class, id))
                .isEqualTo("/uploads/banner.png");
        assertThat(jdbc.queryForObject("SELECT target_type FROM carousel WHERE id = ?", String.class, id))
                .isEqualTo("DESTINATION");
        assertThat(jdbc.queryForObject("SELECT target_id FROM carousel WHERE id = ?", Long.class, id))
                .isEqualTo(destinationId);
        assertThat(jdbc.queryForObject("SELECT sort FROM carousel WHERE id = ?", Integer.class, id))
                .isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT status FROM carousel WHERE id = ?", Integer.class, id))
                .isZero();

        // 再次启用（其余字段不变）；列表仍保留该行且状态回 1。
        JsonNode enabled = updateCarousel(id, "/uploads/banner.png", "DESTINATION", destinationId, 7, 1);
        assertThat(enabled.path("status").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM carousel WHERE id = ?", Integer.class, id))
                .isEqualTo(1);

        // 排序调整后全量列表的名次同步（新行 sort=7 落在最前）。
        JsonNode list = adminCarouselList();
        assertThat(list.get(0).path("id").asLong()).isEqualTo(id);
        assertThat(list.get(0).path("sort").asInt()).isEqualTo(7);
    }

    // ------------------------------------------------------------ 目标校验

    /** 指向不存在 / 已逻辑删的对象一律 400；目标类型、目标 id 与图片地址非法同样 400。 */
    @Test
    void saveRejectsMissingOrDeletedTargets() throws Exception {
        long author = registerUser("carousel_tgt_author");
        long deletedArticle = insertWithStatus(author, "轮播已删攻略", APPROVED, null);
        jdbc.update("UPDATE article SET deleted = 1 WHERE id = ?", deletedArticle);
        long deletedDestination = insertDeletedDestination("轮播已删目的地");

        // 不存在 / 已删攻略 / 已删目的地 → 400，且不落库。
        assertTargetRejected(null, "ARTICLE", 999999L, 0, 1);
        assertTargetRejected(null, "ARTICLE", deletedArticle, 0, 1);
        assertTargetRejected(null, "DESTINATION", deletedDestination, 0, 1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel", Integer.class)).isZero();

        // 目标类型非法 / 缺少目标 id 同样 400。
        assertErrorEnvelope(createCarouselResponse(null, "VIDEO", 1L, 0, 1), 400);
        assertErrorEnvelope(createCarouselResponse(null, "ARTICLE", null, 0, 1), 400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM carousel", Integer.class)).isZero();

        // 编辑时把目标改成已删对象 → 400，原行保持原目标与排序。
        long articleId = insertApproved(author, "仍在的目标攻略", "2026-10-01 09:00:00");
        long id = createCarousel(null, "ARTICLE", articleId, 5, 1).path("id").asLong();
        assertErrorEnvelope(updateCarouselResponse(id, null, "ARTICLE", deletedArticle, 5, 1), 400);
        assertThat(jdbc.queryForObject("SELECT target_id FROM carousel WHERE id = ?", Long.class, id))
                .isEqualTo(articleId);
        assertThat(jdbc.queryForObject("SELECT sort FROM carousel WHERE id = ?", Integer.class, id))
                .isEqualTo(5);
    }

    // ---------------------------------------------------------------- 逻辑删

    /** 删除为逻辑删：列表留行带已删标注；已删行不可编辑、不可重复删除。 */
    @Test
    void logicalDeleteKeepsRowWithFlagAndBlocksRepeat() throws Exception {
        long author = registerUser("carousel_del_author");
        long articleId = insertApproved(author, "删除目标攻略", "2026-10-01 09:00:00");
        long id = createCarousel(null, "ARTICLE", articleId, 9, 1).path("id").asLong();

        assertThat(deleteCarousel(id).getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM carousel WHERE id = ?", Integer.class, id))
                .isEqualTo(1);

        JsonNode listed = findById(adminCarouselList(), id);
        assertThat(listed.path("deleted").asInt()).isEqualTo(1);
        assertThat(listed.path("targetName").asText()).isEqualTo("删除目标攻略");

        // 已删再删 / 编辑已删 / 删除不存在 → 400。
        assertErrorEnvelope(deleteCarousel(id), 400);
        assertErrorEnvelope(updateCarouselResponse(id, null, "ARTICLE", articleId, 9, 1), 400);
        assertErrorEnvelope(deleteCarousel(999999L), 400);
    }

    // ---------------------------------------------------------- 鉴权与校验

    /** 三档鉴权在真实管理接口上成立；图片地址 / 启用状态校验一律 400 信封。 */
    @Test
    void adminAuthGuardsAndFieldValidation() throws Exception {
        // 无 Token 401 / USER 403 / ADMIN 200（读路径）。
        assertErrorEnvelope(getWithToken("/api/admin/carousel/list", null), 401);
        String userToken = registerAndLogin("carousel_auth_user", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/carousel/list", userToken), 403);
        assertThat(getWithToken("/api/admin/carousel/list", adminToken()).getStatusCodeValue())
                .isEqualTo(200);
        // 写路径同属 ADMIN 档。
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson(null, "ARTICLE", 1L, 0, 1), null), 401);
        assertErrorEnvelope(postJson("/api/admin/carousel",
                carouselJson(null, "ARTICLE", 1L, 0, 1), userToken), 403);

        long author = registerUser("carousel_val_author");
        long articleId = insertApproved(author, "校验目标攻略", "2026-10-01 09:00:00");

        // 轮播图地址超长（> 255）→ 400。
        assertErrorEnvelope(createCarouselResponse("/" + "x".repeat(255), "ARTICLE", articleId, 0, 1), 400);
        // 启用状态只能是 0 / 1。
        assertErrorEnvelope(createCarouselResponse(null, "ARTICLE", articleId, 0, 2), 400);
        // 编辑 / 删除不存在的轮播 → 400。
        assertErrorEnvelope(updateCarouselResponse(999999L, null, "ARTICLE", articleId, 0, 1), 400);
        assertErrorEnvelope(deleteCarousel(999999L), 400);
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode adminCarouselList() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/admin/carousel/list", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private JsonNode createCarousel(String imgUrl, String targetType, Long targetId,
                                    Integer sort, Integer status) throws Exception {
        ResponseEntity<String> response = createCarouselResponse(imgUrl, targetType, targetId, sort, status);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> createCarouselResponse(String imgUrl, String targetType, Long targetId,
                                                          Integer sort, Integer status) throws Exception {
        return postJson("/api/admin/carousel", carouselJson(imgUrl, targetType, targetId, sort, status),
                adminToken());
    }

    private JsonNode updateCarousel(long id, String imgUrl, String targetType, Long targetId,
                                    Integer sort, Integer status) throws Exception {
        ResponseEntity<String> response = updateCarouselResponse(id, imgUrl, targetType, targetId, sort, status);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> updateCarouselResponse(long id, String imgUrl, String targetType,
                                                          Long targetId, Integer sort, Integer status)
            throws Exception {
        return putJson("/api/admin/carousel/" + id,
                carouselJson(imgUrl, targetType, targetId, sort, status), adminToken());
    }

    private ResponseEntity<String> deleteCarousel(long id) throws Exception {
        return rest.exchange("/api/admin/carousel/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(adminToken())), String.class);
    }

    private String carouselJson(String imgUrl, String targetType, Long targetId,
                                Integer sort, Integer status) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("imgUrl", imgUrl);
        body.put("targetType", targetType);
        body.put("targetId", targetId);
        body.put("sort", sort);
        body.put("status", status);
        return objectMapper.writeValueAsString(body);
    }

    /** 目标校验失败的统一断言：400 信封 + 提示指向目标不存在 / 已删。 */
    private void assertTargetRejected(String imgUrl, String targetType, Long targetId,
                                      Integer sort, Integer status) throws Exception {
        ResponseEntity<String> response = createCarouselResponse(imgUrl, targetType, targetId, sort, status);
        assertErrorEnvelope(response, 400);
        assertThat(body(response).path("message").asText()).contains("跳转目标");
    }

    /** 未删目的地夹具（自造名称，避免断言依赖种子行；测试基座按 id > 7 清理）。 */
    private long insertDestination(String name) {
        jdbc.update("INSERT INTO destination (name, sort, deleted) VALUES (?, ?, 0)", name, 800);
        return jdbc.queryForObject("SELECT id FROM destination WHERE name = ?", Long.class, name);
    }

    /** 已逻辑删的目的地夹具（插入即带 deleted = 1，测试基座按 id > 7 清理）。 */
    private long insertDeletedDestination(String name) {
        jdbc.update("INSERT INTO destination (name, sort, deleted) VALUES (?, ?, 1)", name, 900);
        return jdbc.queryForObject("SELECT id FROM destination WHERE name = ?", Long.class, name);
    }

    private JsonNode findById(JsonNode list, long id) {
        for (JsonNode node : list) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        throw new AssertionError("列表中找不到条目 " + id);
    }
}
