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
 * 票 05：后台目的地管理（DST1）——全量列表、新增、编辑、带删除保护的逻辑删。
 *
 * <p>接缝只有 HTTP：真启动应用 + 真 MySQL 测试库 + TestRestTemplate。
 * JDBC 只做造数（攻略夹具）与终态核对（deleted 旗标、列值），判据仍从 HTTP 响应观察。
 */
class DestinationManagementApiTest extends ArticleTestSupport {

    // --------------------------------------------------------- 全量列表 / 新增

    /** 全量列表含已删标注；新增后前台目的地入口与发布表单选项同步出现。 */
    @Test
    void createdDestinationAppearsInAdminFullListAndPublicOptions() throws Exception {
        long created = createDestination("测试目的地-新增", "新增简介", 100, "/uploads/demo.png");

        // 后台全量列表含新行（含简介 / 排序 / 封面），未删标注。
        JsonNode row = findById(adminDestinationList(), created);
        assertThat(row.path("name").asText()).isEqualTo("测试目的地-新增");
        assertThat(row.path("intro").asText()).isEqualTo("新增简介");
        assertThat(row.path("sort").asInt()).isEqualTo(100);
        assertThat(row.path("coverImg").asText()).isEqualTo("/uploads/demo.png");
        assertThat(row.path("deleted").asInt()).isZero();
        assertThat(row.path("createTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");

        // 库内真实状态：行落库且未删。
        assertThat(jdbc.queryForObject("SELECT deleted FROM destination WHERE id = ?", Integer.class, created))
                .isZero();

        // 前台目的地入口与发布表单选项（同一公开只读接口）立即含新目的地。
        JsonNode options = body(getWithToken("/api/destination/list", null)).path("data");
        JsonNode option = findById(options, created);
        assertThat(option.path("name").asText()).isEqualTo("测试目的地-新增");

        // 前台简介接口同步可取。
        JsonNode detail = body(getWithToken("/api/destination/" + created, null)).path("data");
        assertThat(detail.path("name").asText()).isEqualTo("测试目的地-新增");
        assertThat(detail.path("intro").asText()).isEqualTo("新增简介");
        assertThat(detail.path("coverImg").asText()).isEqualTo("/uploads/demo.png");

        // 后台全量列表按 sort ASC、并列 id ASC（新行 sort=100 落在种子 1–7 之后）。
        List<Integer> sorts = new ArrayList<>();
        adminDestinationList().forEach(node -> sorts.add(node.path("sort").asInt()));
        assertThat(sorts).isSorted();
    }

    // ------------------------------------------------------------------ 编辑

    /** 编辑名称 / 简介 / 排序 / 封面图全部生效；改成自己的原名允许（判重排除自身）。 */
    @Test
    void editUpdatesAllFieldsAndAllowsOwnName() throws Exception {
        long created = createDestination("测试目的地-待编辑", "旧简介", 200, null);

        ResponseEntity<String> response = updateDestination(created,
                "测试目的地-已编辑", "新简介", 5, "/uploads/cover-new.png");
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("name").asText()).isEqualTo("测试目的地-已编辑");
        assertThat(data.path("intro").asText()).isEqualTo("新简介");
        assertThat(data.path("sort").asInt()).isEqualTo(5);
        assertThat(data.path("coverImg").asText()).isEqualTo("/uploads/cover-new.png");

        // 库内真实列值。
        assertThat(jdbc.queryForObject("SELECT name FROM destination WHERE id = ?", String.class, created))
                .isEqualTo("测试目的地-已编辑");
        assertThat(jdbc.queryForObject("SELECT intro FROM destination WHERE id = ?", String.class, created))
                .isEqualTo("新简介");
        assertThat(jdbc.queryForObject("SELECT sort FROM destination WHERE id = ?", Integer.class, created))
                .isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT cover_img FROM destination WHERE id = ?", String.class, created))
                .isEqualTo("/uploads/cover-new.png");

        // 前台入口与简介同步更新。
        JsonNode options = body(getWithToken("/api/destination/list", null)).path("data");
        assertThat(findById(options, created).path("name").asText()).isEqualTo("测试目的地-已编辑");
        assertThat(body(getWithToken("/api/destination/" + created, null)).path("data")
                .path("intro").asText()).isEqualTo("新简介");

        // 改成自己的原名 → 允许（判重排除自身）。
        assertThat(updateDestination(created, "测试目的地-已编辑", "新简介", 5, null)
                .getStatusCodeValue()).isEqualTo(200);
    }

    // ---------------------------------------------------------------- 逻辑删

    /** 删除空目的地成功且从前台一切入口消失；仍有未删除攻略的目的地被拒（400）。 */
    @Test
    void deleteEmptyDestinationSucceedsButProtectedWhenActiveArticleExists() throws Exception {
        // 空目的地：删除成功，前台选项与简介 404，后台列表留行带已删标注。
        long empty = createDestination("测试目的地-空", "空目的地", 300, null);
        assertThat(deleteDestination(empty).getStatusCodeValue()).isEqualTo(200);

        assertThat(optionIds(body(getWithToken("/api/destination/list", null)).path("data")))
                .doesNotContain(empty);
        assertErrorEnvelope(getWithToken("/api/destination/" + empty, null), 404);
        JsonNode listedDeleted = findById(adminDestinationList(), empty);
        assertThat(listedDeleted.path("deleted").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT deleted FROM destination WHERE id = ?", Integer.class, empty))
                .isEqualTo(1);

        // 有未删除攻略的目的地：删除保护拦截 400，提示先处理攻略。
        long author = registerUser("destdel_author");
        long occupied = createDestination("测试目的地-有攻略", "有攻略", 301, null);
        long articleId = insertApprovedAt(author, occupied, "删除保护攻略");

        ResponseEntity<String> protectedDelete = deleteDestination(occupied);
        assertErrorEnvelope(protectedDelete, 400);
        assertThat(body(protectedDelete).path("message").asText()).contains("先处理攻略");
        assertThat(jdbc.queryForObject("SELECT deleted FROM destination WHERE id = ?", Integer.class, occupied))
                .isZero();

        // 攻略被逻辑删后不再阻挡：目的地可删。
        jdbc.update("UPDATE article SET deleted = 1 WHERE id = ?", articleId);
        assertThat(deleteDestination(occupied).getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT deleted FROM destination WHERE id = ?", Integer.class, occupied))
                .isEqualTo(1);

        // 已删再删 / 删不存在 → 400。
        assertErrorEnvelope(deleteDestination(empty), 400);
        assertErrorEnvelope(deleteDestination(999999L), 400);
    }

    // ------------------------------------------------------------------ 判重

    /** 未删除范围同名判重 400；与已逻辑删除的同名不冲突，名字可复用。 */
    @Test
    void duplicateNamesRejectedInActiveScopeAndReusableAfterDelete() throws Exception {
        long existing = createDestination("判重目的地", null, 400, null);

        // 与未删目的地同名新增 → 400，且不落库（active 同名仍只有一条）。
        assertErrorEnvelope(createDestinationResponse("判重目的地", null, 400, null), 400);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM destination WHERE name = '判重目的地' AND deleted = 0", Integer.class))
                .isEqualTo(1);

        long second = createDestination("判重目的地B", null, 401, null);

        // 编辑撞另一条未删目的地 → 400；改成自己原名 → 允许。
        assertErrorEnvelope(updateDestination(second, "判重目的地", null, 401, null), 400);
        assertThat(updateDestination(second, "判重目的地B", null, 401, null).getStatusCodeValue())
                .isEqualTo(200);

        // 逻辑删后名字可复用：新增与已删同名不冲突。
        assertThat(deleteDestination(existing).getStatusCodeValue()).isEqualTo(200);
        long reused = createDestination("判重目的地", null, 402, null);
        assertThat(reused).isNotEqualTo(existing);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM destination WHERE name = '判重目的地' AND deleted = 0", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM destination WHERE name = '判重目的地' AND deleted = 1", Integer.class))
                .isEqualTo(1);

        // 编辑到已逻辑删除的同名同样允许（判重只落未删除范围）。
        long removed = createDestination("判重改名", null, 403, null);
        long target = createDestination("判重改名B", null, 404, null);
        assertThat(deleteDestination(removed).getStatusCodeValue()).isEqualTo(200);
        assertThat(updateDestination(target, "判重改名", null, 404, null).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT name FROM destination WHERE id = ?", String.class, target))
                .isEqualTo("判重改名");
    }

    // ---------------------------------------------------------- 校验与鉴权

    /** 三档鉴权在真实管理接口上成立；名称 / 简介 / 封面地址校验与不存在目标一律 400 信封。 */
    @Test
    void validationAndAdminAuthGuards() throws Exception {
        // 无 Token 401 / USER 403 / ADMIN 200（读路径）。
        assertErrorEnvelope(getWithToken("/api/admin/destination/list", null), 401);
        String userToken = registerAndLogin("destauth_user", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/destination/list", userToken), 403);
        assertThat(getWithToken("/api/admin/destination/list", adminToken()).getStatusCodeValue())
                .isEqualTo(200);
        // 写路径同属 ADMIN 档：无 Token 401、USER 403。
        assertErrorEnvelope(createDestinationResponse("鉴权目的地", null, 0, null, null), 401);
        assertErrorEnvelope(postJson("/api/admin/destination", destinationJson("鉴权目的地", null, 0, null),
                userToken), 403);

        // 空名 / 全空白 / 超长（> 50 字符）/ 简介超长（> 500）/ 封面地址超长（> 255）→ 400。
        assertErrorEnvelope(createDestinationResponse(null, null, 0, null), 400);
        assertErrorEnvelope(createDestinationResponse("   ", null, 0, null), 400);
        assertErrorEnvelope(createDestinationResponse("a".repeat(51), null, 0, null), 400);
        assertErrorEnvelope(createDestinationResponse("简介超长目的地", "b".repeat(501), 0, null), 400);
        assertErrorEnvelope(createDestinationResponse("封面超长目的地", null, 0, "/" + "c".repeat(256)), 400);

        // 编辑 / 删除不存在的目的地 → 400。
        assertErrorEnvelope(updateDestination(999999L, "任意名称", null, 0, null), 400);
        assertErrorEnvelope(deleteDestination(999999L), 400);
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode adminDestinationList() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/admin/destination/list", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private long createDestination(String name, String intro, int sort, String coverImg) throws Exception {
        ResponseEntity<String> response = createDestinationResponse(name, intro, sort, coverImg);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("deleted").asInt()).isZero();
        return data.path("id").asLong();
    }

    private ResponseEntity<String> createDestinationResponse(String name, String intro, int sort,
                                                             String coverImg) throws Exception {
        return createDestinationResponse(name, intro, sort, coverImg, adminToken());
    }

    private ResponseEntity<String> createDestinationResponse(String name, String intro, int sort,
                                                             String coverImg, String token) throws Exception {
        return postJson("/api/admin/destination", destinationJson(name, intro, sort, coverImg), token);
    }

    private ResponseEntity<String> updateDestination(long id, String name, String intro, int sort,
                                                     String coverImg) throws Exception {
        return putJson("/api/admin/destination/" + id,
                destinationJson(name, intro, sort, coverImg), adminToken());
    }

    private ResponseEntity<String> deleteDestination(long id) throws Exception {
        return rest.exchange("/api/admin/destination/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(adminToken())), String.class);
    }

    private String destinationJson(String name, String intro, Integer sort, String coverImg) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("intro", intro);
        body.put("sort", sort);
        body.put("coverImg", coverImg);
        return objectMapper.writeValueAsString(body);
    }

    private List<Long> optionIds(JsonNode options) {
        List<Long> ids = new ArrayList<>();
        options.forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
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
