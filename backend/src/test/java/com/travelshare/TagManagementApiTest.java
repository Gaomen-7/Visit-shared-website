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
 * 票 04：后台标签管理（AD3）——全量列表、新增、改名、逻辑删。
 *
 * <p>接缝只有 HTTP：真启动应用 + 真 MySQL 测试库 + TestRestTemplate。
 * JDBC 只做造数（攻略夹具、tag 关联行）与终态核对（deleted 旗标、关联行留库），判据仍从 HTTP 响应观察。
 */
class TagManagementApiTest extends ArticleTestSupport {

    // --------------------------------------------------------- 全量列表 / 新增

    /** 全量列表含已删标注、按 id 升序、不分页；新增后立即出现在发布表单的标签选项里。 */
    @Test
    void fullListIncludesDeletedMarksAndNewTagAppearsInPublicOptions() throws Exception {
        long created = createTag("新增可见标签");

        // 后台全量列表含新行且未删（后台全集）。
        JsonNode activeRow = findById(adminTagList(), created);
        assertThat(activeRow.path("name").asText()).isEqualTo("新增可见标签");
        assertThat(activeRow.path("deleted").asInt()).isZero();

        // 发布表单选项（公开只读）立即含新标签。
        JsonNode options = body(getWithToken("/api/tag/list", null)).path("data");
        assertThat(optionIds(options)).contains(created);
        assertThat(findById(options, created).path("name").asText()).isEqualTo("新增可见标签");

        // 库内真实状态：行落库且未删。
        assertThat(jdbc.queryForObject("SELECT deleted FROM tag WHERE id = ?", Integer.class, created))
                .isZero();

        // 逻辑删后仍留在后台列表，带 deleted=1 标注（后台全集）。
        assertThat(deleteTag(created).getStatusCodeValue()).isEqualTo(200);
        JsonNode listed = findById(adminTagList(), created);
        assertThat(listed.path("name").asText()).isEqualTo("新增可见标签");
        assertThat(listed.path("deleted").asInt()).isEqualTo(1);
        assertThat(listed.path("createTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");

        // 全量列表按 id 升序（不分页）。
        List<Long> listedIds = new ArrayList<>();
        adminTagList().forEach(node -> listedIds.add(node.path("id").asLong()));
        assertThat(listedIds).isSorted();
    }

    // ------------------------------------------------------------------ 改名

    /** 改名后前台攻略详情的标签展示与发布表单选项同步更新。 */
    @Test
    void renamePropagatesToPublicArticleDetail() throws Exception {
        long author = registerUser("tagrename_author");
        long articleId = insertApproved(author, "改名联动攻略", "2026-10-01 09:00:00");
        long tagId = createTag("旧名标签");
        associateTag(articleId, tagId);

        assertThat(publicTagNames(articleId)).containsExactly("旧名标签");

        assertThat(renameTag(tagId, "新名标签").getStatusCodeValue()).isEqualTo(200);

        assertThat(jdbc.queryForObject("SELECT name FROM tag WHERE id = ?", String.class, tagId))
                .isEqualTo("新名标签");
        assertThat(publicTagNames(articleId)).containsExactly("新名标签");
        assertThat(optionNames(body(getWithToken("/api/tag/list", null)).path("data")))
                .contains("新名标签")
                .doesNotContain("旧名标签");
    }

    // ---------------------------------------------------------------- 逻辑删

    /** 逻辑删后标签从前台选项与攻略详情消失；tag 行与 article_tag 历史关联行留库。 */
    @Test
    void logicalDeleteHidesTagButKeepsRelationRows() throws Exception {
        long author = registerUser("tagdel_author");
        long articleId = insertApproved(author, "删除联动攻略", "2026-10-01 09:00:00");
        long tagId = createTag("待下线标签");
        associateTag(articleId, tagId);
        assertThat(publicTagNames(articleId)).containsExactly("待下线标签");

        assertThat(deleteTag(tagId).getStatusCodeValue()).isEqualTo(200);

        // 前台发布表单选项与攻略详情展示同步消失。
        assertThat(optionIds(body(getWithToken("/api/tag/list", null)).path("data")))
                .doesNotContain(tagId);
        assertThat(publicTagNames(articleId)).isEmpty();

        // 行留库：tag.deleted=1，article_tag 历史关联行不清理。
        assertThat(jdbc.queryForObject("SELECT deleted FROM tag WHERE id = ?", Integer.class, tagId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article_tag WHERE tag_id = ?",
                Integer.class, tagId)).isEqualTo(1);

        // 已删再删 / 删不存在 → 400。
        assertErrorEnvelope(deleteTag(tagId), 400);
        assertErrorEnvelope(deleteTag(999999L), 400);
    }

    // ------------------------------------------------------------------ 判重

    /** 未删除范围同名判重 400；与已逻辑删除的同名不冲突，名字可复用。 */
    @Test
    void duplicateNamesRejectedInActiveScopeAndReusableAfterDelete() throws Exception {
        long existing = createTag("判重标签");

        // 与未删标签同名新增 → 400，且不落库（active 同名仍只有一条）。
        assertErrorEnvelope(createTagResponse("判重标签"), 400);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE name = '判重标签' AND deleted = 0", Integer.class))
                .isEqualTo(1);

        long second = createTag("判重标签B");

        // 改名撞另一条未删标签 → 400；改成自己原名 → 允许（排除自身）。
        assertErrorEnvelope(renameTagResponse(second, "判重标签"), 400);
        assertThat(renameTag(second, "判重标签B").getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT name FROM tag WHERE id = ?", String.class, second))
                .isEqualTo("判重标签B");

        // 逻辑删后名字可复用：新增与已删同名不冲突。
        assertThat(deleteTag(existing).getStatusCodeValue()).isEqualTo(200);
        long reused = createTag("判重标签");
        assertThat(reused).isNotEqualTo(existing);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE name = '判重标签' AND deleted = 0", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE name = '判重标签' AND deleted = 1", Integer.class))
                .isEqualTo(1);

        // 改名到已逻辑删除的同名同样允许（判重只落未删除范围）。
        long removed = createTag("判重改名");
        long target = createTag("判重改名B");
        assertThat(deleteTag(removed).getStatusCodeValue()).isEqualTo(200);
        assertThat(renameTag(target, "判重改名").getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT name FROM tag WHERE id = ?", String.class, target))
                .isEqualTo("判重改名");
    }

    // ---------------------------------------------------------- 校验与鉴权

    /** 三档鉴权在真实管理接口上成立；名称校验与不存在目标一律 400 信封。 */
    @Test
    void validationAndAdminAuthGuards() throws Exception {
        // 无 Token 401 / USER 403 / ADMIN 200（读路径）。
        assertErrorEnvelope(getWithToken("/api/admin/tag/list", null), 401);
        String userToken = registerAndLogin("tagauth_user", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/tag/list", userToken), 403);
        assertThat(getWithToken("/api/admin/tag/list", adminToken()).getStatusCodeValue())
                .isEqualTo(200);
        // 写路径同属 ADMIN 档：无 Token 401、USER 403（拦截器按 /api/admin 前缀覆盖全部方法）。
        assertErrorEnvelope(postJson("/api/admin/tag", nameJson("鉴权标签"), null), 401);
        assertErrorEnvelope(postJson("/api/admin/tag", nameJson("鉴权标签"), userToken), 403);

        // 空名 / 全空白 / 超长（> 30 字符）/ 缺字段 → 400。
        assertErrorEnvelope(createTagResponse(null), 400);
        assertErrorEnvelope(createTagResponse("   "), 400);
        assertErrorEnvelope(createTagResponse("a".repeat(31)), 400);
        assertErrorEnvelope(postJson("/api/admin/tag", "{}", adminToken()), 400);

        // 改名 / 删除不存在的标签 → 400。
        assertErrorEnvelope(renameTagResponse(999999L, "任意名称"), 400);
        assertErrorEnvelope(renameTagResponse(999999L, null), 400);
        assertErrorEnvelope(deleteTag(999999L), 400);
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode adminTagList() throws Exception {
        ResponseEntity<String> response = getWithToken("/api/admin/tag/list", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private long createTag(String name) throws Exception {
        ResponseEntity<String> response = createTagResponse(name);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("deleted").asInt()).isZero();
        return data.path("id").asLong();
    }

    private ResponseEntity<String> createTagResponse(String name) throws Exception {
        return postJson("/api/admin/tag", nameJson(name), adminToken());
    }

    private ResponseEntity<String> renameTagResponse(long id, String name) throws Exception {
        return putJson("/api/admin/tag/" + id, nameJson(name), adminToken());
    }

    private ResponseEntity<String> renameTag(long id, String name) throws Exception {
        ResponseEntity<String> response = renameTagResponse(id, name);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return response;
    }

    private ResponseEntity<String> deleteTag(long id) throws Exception {
        return rest.exchange("/api/admin/tag/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(adminToken())), String.class);
    }

    private String nameJson(String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        return objectMapper.writeValueAsString(body);
    }

    /** 前台攻略详情的标签展示（公开读路径），返回名称序列。 */
    private List<String> publicTagNames(long articleId) throws Exception {
        ResponseEntity<String> response = getWithToken("/api/article/" + articleId, null);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        List<String> names = new ArrayList<>();
        body(response).path("data").path("tags")
                .forEach(node -> names.add(node.path("name").asText()));
        return names;
    }

    private List<Long> optionIds(JsonNode options) {
        List<Long> ids = new ArrayList<>();
        options.forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }

    private List<String> optionNames(JsonNode options) {
        List<String> names = new ArrayList<>();
        options.forEach(node -> names.add(node.path("name").asText()));
        return names;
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
