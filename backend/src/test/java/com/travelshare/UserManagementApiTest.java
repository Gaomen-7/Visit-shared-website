package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 02：后台用户管理（AD1）。
 * 分页巡查、禁用/启用、重置密码、角色分配、自保护与存量内容保持。
 */
class UserManagementApiTest extends IntegrationTestBase {

    // ------------------------------------------------------------- 分页巡查

    @Test
    void pageFiltersByKeywordRoleAndStatusAndReturnsDocumentedFields() throws Exception {
        long alpha = registerUser("umsfilter_a");
        long beta = registerUser("umsfilter_b");
        long gamma = registerUser("umsfilter_c");
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "关键词甲", alpha);
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "关键词乙", beta);
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "别处丙", gamma);

        // 关键词按昵称模糊命中两行；行含 username/nickname/role/status/createTime。
        JsonNode byNickname = adminPage("keyword=关键词");
        assertThat(byNickname.path("total").asLong()).isEqualTo(2);
        JsonNode row = byNickname.path("records").get(0);
        assertThat(row.path("username").asText()).startsWith("umsfilter_");
        assertThat(row.path("nickname").asText()).contains("关键词");
        assertThat(row.path("role").asText()).isEqualTo("USER");
        assertThat(row.path("status").asInt()).isEqualTo(1);
        assertThat(row.path("createTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");

        // 关键词按用户名模糊。
        assertThat(adminPage("keyword=umsfilter_b").path("records").get(0).path("username").asText())
                .isEqualTo("umsfilter_b");

        // 角色过滤：把 beta 升为 ADMIN 后只命中一行。
        assertThat(putAdmin("/api/admin/user/role", roleJson(beta, "ADMIN")).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(adminPage("keyword=umsfilter&role=ADMIN").path("total").asLong()).isEqualTo(1);
        assertThat(adminPage("keyword=umsfilter&role=USER").path("total").asLong()).isEqualTo(2);

        // 状态过滤：禁用 gamma 后 status=0 只命中一行。
        assertThat(putAdmin("/api/admin/user/status", statusJson(gamma, 0)).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(adminPage("keyword=umsfilter&status=0").path("total").asLong()).isEqualTo(1);
        assertThat(adminPage("keyword=umsfilter&status=1").path("total").asLong()).isEqualTo(2);
    }

    @Test
    void pageBaselineAndInvalidFiltersAreRejected() throws Exception {
        for (int i = 1; i <= 12; i++) {
            registerUser(String.format("ums_page_%02d", i));
        }

        JsonNode data = adminPage("keyword=ums_page");
        assertThat(data.path("records").size()).isEqualTo(10);
        assertThat(data.path("total").asLong()).isEqualTo(12);
        assertThat(data.path("pages").asLong()).isEqualTo(2);
        assertThat(adminPage("keyword=ums_page&pageNum=2").path("records").size()).isEqualTo(2);

        assertErrorEnvelope(adminGet("/api/admin/user/page", "pageNum=0"), 400);
        assertErrorEnvelope(adminGet("/api/admin/user/page", "pageSize=0"), 400);
        assertErrorEnvelope(adminGet("/api/admin/user/page", "role=SUPER"), 400);
        assertErrorEnvelope(adminGet("/api/admin/user/page", "status=2"), 400);
    }

    // ----------------------------------------------------------- 禁用 / 启用

    @Test
    void disableRejectsLoginAndEnableRestoresIt() throws Exception {
        String token = registerAndLogin("umsdisable", "123456");
        long id = userIdOf("umsdisable");

        assertThat(putAdmin("/api/admin/user/status", statusJson(id, 0)).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM user WHERE id = ?", Integer.class, id)).isZero();

        ResponseEntity<String> denied = postJson("/api/auth/login",
                "{\"username\":\"umsdisable\",\"password\":\"123456\"}", null);
        assertErrorEnvelope(denied, 400);
        assertThat(body(denied).path("message").asText()).contains("禁用");

        // 定案：P0 无黑名单，禁用不立即失效在途 token（至多 2 小时随过期失效）。
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        assertThat(putAdmin("/api/admin/user/status", statusJson(id, 1)).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM user WHERE id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(postJson("/api/auth/login",
                "{\"username\":\"umsdisable\",\"password\":\"123456\"}", null).getStatusCodeValue())
                .isEqualTo(200);
    }

    @Test
    void disabledUserKeepsApprovedArticleVisible() throws Exception {
        long userId = registerUser("umscontent");
        jdbc.update("INSERT INTO article (user_id, destination_id, title, content, content_text,"
                        + " cover_img, days, cost, view_count, like_count, collect_count, comment_count,"
                        + " status, reject_reason, deleted, create_time)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, 1L, "禁用作者的攻略", "<p>正文</p>", "正文", null, 3, 1000,
                0, 0, 0, 0, 2, null, 0, "2026-10-20 09:00:00");
        long articleId = jdbc.queryForObject("SELECT id FROM article WHERE title = ?",
                Long.class, "禁用作者的攻略");
        assertThat(getWithToken("/api/article/" + articleId, null).getStatusCodeValue()).isEqualTo(200);

        assertThat(putAdmin("/api/admin/user/status", statusJson(userId, 0)).getStatusCodeValue())
                .isEqualTo(200);

        // 账号治理与内容治理分离：已通过攻略在前台详情与列表口径下仍可见。
        assertThat(getWithToken("/api/article/" + articleId, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(body(getWithToken("/api/article/page", null)).path("data").path("total").asLong())
                .isEqualTo(1);
    }

    // ------------------------------------------------------------- 重置密码

    @Test
    void resetPasswordSetsFixedDefaultAndIsUsable() throws Exception {
        registerAndLogin("umsreset", "654321");
        long id = userIdOf("umsreset");
        String before = jdbc.queryForObject("SELECT password FROM user WHERE id = ?", String.class, id);

        ResponseEntity<String> reset = putAdmin("/api/admin/user/password/reset",
                "{\"id\":" + id + "}");
        assertThat(reset.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(reset).path("data").path("password").asText()).isEqualTo("123456");

        // 库内真实状态：写入的是 123456 的 BCrypt 密文，而非明文。
        String after = jdbc.queryForObject("SELECT password FROM user WHERE id = ?", String.class, id);
        assertThat(after).isNotEqualTo(before);
        assertThat(after).isNotEqualTo("123456");
        assertThat(after).matches("^\\$2[aby]\\$.*");

        assertThat(postJson("/api/auth/login",
                "{\"username\":\"umsreset\",\"password\":\"123456\"}", null).getStatusCodeValue())
                .isEqualTo(200);
        assertErrorEnvelope(postJson("/api/auth/login",
                "{\"username\":\"umsreset\",\"password\":\"654321\"}", null), 400);
    }

    // ------------------------------------------------------------- 角色分配

    @Test
    void roleAssignmentTakesEffectOnNextLogin() throws Exception {
        long id = registerUser("umsrole");

        assertThat(putAdmin("/api/admin/user/role", roleJson(id, "ADMIN")).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT role FROM user WHERE id = ?", String.class, id))
                .isEqualTo("ADMIN");

        ResponseEntity<String> promotedLogin = postJson("/api/auth/login",
                "{\"username\":\"umsrole\",\"password\":\"123456\"}", null);
        String promotedToken = body(promotedLogin).path("data").path("token").asText();
        assertThat(body(promotedLogin).path("data").path("role").asText()).isEqualTo("ADMIN");
        assertThat(getWithToken("/api/admin/user/page", promotedToken).getStatusCodeValue())
                .isEqualTo(200);

        assertThat(putAdmin("/api/admin/user/role", roleJson(id, "USER")).getStatusCodeValue())
                .isEqualTo(200);
        ResponseEntity<String> demotedLogin = postJson("/api/auth/login",
                "{\"username\":\"umsrole\",\"password\":\"123456\"}", null);
        String demotedToken = body(demotedLogin).path("data").path("token").asText();
        assertThat(body(demotedLogin).path("data").path("role").asText()).isEqualTo("USER");
        assertErrorEnvelope(getWithToken("/api/admin/user/page", demotedToken), 403);
    }

    // --------------------------------------------------- 校验与自保护

    @Test
    void invalidActionsAndSelfProtectionAreRejected() throws Exception {
        long id = registerUser("umsinvalid");

        assertErrorEnvelope(putAdmin("/api/admin/user/status", statusJson(id, 2)), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/status", "{\"id\":" + id + "}"), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/role", roleJson(id, "SUPER")), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/role", "{\"id\":" + id + "}"), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/password/reset", "{}"), 400);

        long missing = 999999L;
        assertErrorEnvelope(putAdmin("/api/admin/user/status", statusJson(missing, 0)), 404);
        assertErrorEnvelope(putAdmin("/api/admin/user/role", roleJson(missing, "USER")), 404);
        assertErrorEnvelope(putAdmin("/api/admin/user/password/reset",
                "{\"id\":" + missing + "}"), 404);

        long adminId = userIdOf(ADMIN_USERNAME);
        assertErrorEnvelope(putAdmin("/api/admin/user/status", statusJson(adminId, 0)), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/status", statusJson(adminId, 1)), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/role", roleJson(adminId, "USER")), 400);
        assertErrorEnvelope(putAdmin("/api/admin/user/role", roleJson(adminId, "ADMIN")), 400);
        ResponseEntity<String> selfReset = putAdmin("/api/admin/user/password/reset",
                "{\"id\":" + adminId + "}");
        assertErrorEnvelope(selfReset, 400);
        assertThat(body(selfReset).path("message").asText()).contains("个人中心");

        assertThat(jdbc.queryForObject("SELECT role FROM user WHERE id = ?", String.class, adminId))
                .isEqualTo("ADMIN");
        assertThat(jdbc.queryForObject("SELECT status FROM user WHERE id = ?", Integer.class, adminId))
                .isEqualTo(1);
    }

    // ------------------------------------------------------------------- 工具

    private long registerUser(String username) throws Exception {
        registerAndLogin(username, "123456");
        return userIdOf(username);
    }

    private String statusJson(long id, int status) {
        return "{\"id\":" + id + ",\"status\":" + status + "}";
    }

    private String roleJson(long id, String role) {
        return "{\"id\":" + id + ",\"role\":\"" + role + "\"}";
    }

    private ResponseEntity<String> putAdmin(String path, String json) throws Exception {
        return putJson(path, json, adminToken());
    }

    private ResponseEntity<String> adminGet(String path, String query) throws Exception {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(path);
        if (query != null && !query.isEmpty()) {
            builder.query(query);
        }
        return rest.exchange(builder.build().encode().toUri(), HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(adminToken())), String.class);
    }

    private JsonNode adminPage(String query) throws Exception {
        ResponseEntity<String> response = adminGet("/api/admin/user/page", query);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }
}
