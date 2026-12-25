package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 后台用户管理集成测试（FR-ADMIN-USER-01 / GDD §0.3 P0 边界）。
 *
 * <p>覆盖：ADMIN 权限边界（401 / 403）、分页筛选且绝不返回 password、禁用后登录被拒 / 重新启用恢复、
 * 在途 token 不被强制失效（无 Redis / 黑名单）、禁用用户存量通过攻略仍前台可见、自保护 400、非法 status 400、404。
 */
class AdminUserApiTest extends ReadApiTestSupport {

    private static final Set<String> USER_FIELDS = new HashSet<>(Arrays.asList(
            "id", "username", "nickname", "avatar", "intro", "role", "status", "createTime", "updateTime"));

    /** 共享测试底座只清非 ADMIN 用户；本类会临时造第二个 ADMIN，测试前先清掉任何遗留的额外 ADMIN。 */
    @org.junit.jupiter.api.BeforeEach
    void cleanExtraAdmins() {
        jdbc.update("DELETE FROM `user` WHERE role = 'ADMIN' AND username <> 'admin'");
    }

    // ------------------------------------------------------------------
    // 1. 统一权限边界
    // ------------------------------------------------------------------

    @Test
    void adminUserEndpointsRejectGuestAndNormalUser() throws Exception {
        String userToken = registerAndLogin("usernormal", "123456");
        String statusJson = "{\"status\":0}";

        assertErrorEnvelope(getWithToken("/api/admin/user/page", null), 401);
        assertErrorEnvelope(putJson("/api/admin/user/1/status", statusJson, null), 401);
        assertErrorEnvelope(getWithToken("/api/admin/user/page", userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/user/1/status", statusJson, userToken), 403);
    }

    // ------------------------------------------------------------------
    // 2. 分页列表：筛选、字段白名单、无 password、排除已删
    // ------------------------------------------------------------------

    @Test
    void pageFiltersWhitelistFieldsAndNeverReturnsPassword() throws Exception {
        String admin = adminToken();
        registerAndLogin("alice", "123456");
        registerAndLogin("bob", "123456");
        registerAndLogin("charlie", "123456");
        long aliceId = userIdOf("alice");
        long bobId = userIdOf("bob");
        long charlieId = userIdOf("charlie");
        jdbc.update("UPDATE user SET nickname = ?, avatar = ?, intro = ? WHERE id = ?",
                "爱旅行", "/uploads/alice.jpg", "喜欢海边", aliceId);
        jdbc.update("UPDATE user SET status = 0 WHERE id = ?", bobId);
        jdbc.update("UPDATE user SET deleted = 1 WHERE id = ?", charlieId);

        // 默认分页：admin + alice + bob（charlie 已删排除），total = 3
        ResponseEntity<String> pageResp = getWithToken("/api/admin/user/page", admin);
        assertThat(pageResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(pageResp).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(3);
        assertThat(data.path("records")).hasSize(3);
        // 整包响应不泄露 password 字段（含 BCrypt 密文）
        assertThat(pageResp.getBody()).doesNotContain("password").doesNotContain("$2a$");

        JsonNode alice = null;
        for (JsonNode row : data.path("records")) {
            assertThat(fieldNames(row)).containsExactlyInAnyOrderElementsOf(USER_FIELDS);
            if (row.path("id").asLong() == aliceId) {
                alice = row;
            }
        }
        assertThat(alice).isNotNull();
        assertThat(alice.path("username").asText()).isEqualTo("alice");
        assertThat(alice.path("nickname").asText()).isEqualTo("爱旅行");
        assertThat(alice.path("avatar").asText()).isEqualTo("/uploads/alice.jpg");
        assertThat(alice.path("role").asText()).isEqualTo("USER");
        assertThat(alice.path("status").asInt()).isEqualTo(1);
        assertThat(alice.path("createTime").asText()).isNotBlank();

        // keyword 匹配用户名或昵称
        JsonNode byUsername = body(getWithToken("/api/admin/user/page?keyword=ali", admin)).path("data");
        assertThat(byUsername.path("total").asLong()).isEqualTo(1);
        assertThat(byUsername.path("records").get(0).path("id").asLong()).isEqualTo(aliceId);
        JsonNode byNickname = body(getWithToken("/api/admin/user/page?keyword="
                + "爱旅行", admin)).path("data");
        assertThat(byNickname.path("total").asLong()).isEqualTo(1);
        assertThat(byNickname.path("records").get(0).path("id").asLong()).isEqualTo(aliceId);

        // status 筛选
        JsonNode disabled = body(getWithToken("/api/admin/user/page?status=0", admin)).path("data");
        assertThat(disabled.path("total").asLong()).isEqualTo(1);
        assertThat(disabled.path("records").get(0).path("id").asLong()).isEqualTo(bobId);
        JsonNode enabled = body(getWithToken("/api/admin/user/page?status=1", admin)).path("data");
        assertThat(enabled.path("total").asLong()).isEqualTo(2);
        assertThat(idsOf(enabled.path("records"))).containsExactlyInAnyOrder(1L, aliceId);

        // 非法 status → 400
        assertErrorEnvelope(getWithToken("/api/admin/user/page?status=2", admin), 400);
        assertErrorEnvelope(getWithToken("/api/admin/user/page?status=-1", admin), 400);

        // 分页参数：pageSize 截断上限 50、页内条数正确
        JsonNode page1 = body(getWithToken("/api/admin/user/page?pageNum=1&pageSize=2", admin)).path("data");
        assertThat(page1.path("total").asLong()).isEqualTo(3);
        assertThat(page1.path("pages").asLong()).isEqualTo(2);
        assertThat(page1.path("records")).hasSize(2);
        JsonNode page2 = body(getWithToken("/api/admin/user/page?pageNum=2&pageSize=2", admin)).path("data");
        assertThat(page2.path("records")).hasSize(1);
        JsonNode capped = body(getWithToken("/api/admin/user/page?pageSize=100", admin)).path("data");
        assertThat(capped.path("records")).hasSize(3);
    }

    // ------------------------------------------------------------------
    // 3. 启用 / 禁用：登录拦截、在途 token、重新启用、存量攻略保持可见
    // ------------------------------------------------------------------

    @Test
    void disableBlocksLoginRevokesInFlightTokenAndReenableRestores() throws Exception {
        String admin = adminToken();
        String alice = registerAndLogin("disalice", "123456");
        long aliceId = userIdOf("disalice");
        long dst = insertKey("INSERT INTO destination (name, cover_img, intro, sort, deleted) VALUES (?, ?, ?, ?, ?)",
                "禁用目的地", "/uploads/dst.jpg", "简介", 0, 0);
        // alice 的一篇已通过攻略（存量内容）
        long articleId = insertKey("INSERT INTO article (user_id, destination_id, title, content, content_text, "
                + "cover_img, status, deleted, create_time, update_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                aliceId, dst, "存量可见攻略", "<p>正文</p>", "正文", "/uploads/202612/cover.jpg", 2, 0,
                java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 10, 0, 0)),
                java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 10, 0, 0)));

        // 初始登录成功 + 前台攻略可见
        assertLoginStatus("disalice", "123456", 200);
        assertThat(getWithToken("/api/article/" + articleId, null).getStatusCodeValue()).isEqualTo(200);

        // 管理员禁用：200，库内 status=0
        assertThat(putStatus(admin, aliceId, 0).getStatusCodeValue()).isEqualTo(200);
        assertThat(userStatus(aliceId)).isZero();

        // 禁用后登录被拒（400 且提示禁用）；错误密码仍走统一提示
        ResponseEntity<String> blocked = postJson("/api/auth/login",
                "{\"username\":\"disalice\",\"password\":\"123456\"}", null);
        assertErrorEnvelope(blocked, 400);
        assertThat(body(blocked).path("message").asText()).contains("禁用");
        assertThat(postJson("/api/auth/login", "{\"username\":\"disalice\",\"password\":\"wrongpass\"}", null)
                .getStatusCodeValue()).isEqualTo(400);

        // P1-3（取代 P0「在途 token 仍有效」边界）：禁用落库即写 Redis 禁用标记，旧 JWT 未过期也立刻 401 踢下线
        ResponseEntity<String> revoked = getWithToken("/api/user/profile", alice);
        assertErrorEnvelope(revoked, 401);
        assertThat(body(revoked).path("message").asText()).contains("禁用");

        // 存量内容保持：禁用用户已通过的攻略前台依旧可见
        assertThat(getWithToken("/api/article/" + articleId, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(body(getWithToken("/api/article/page?keyword="
                + "存量可见攻略", null)).path("data").path("total").asLong())
                .isEqualTo(1);

        // 重新启用：200，库内 status=1；新登录成功
        assertThat(putStatus(admin, aliceId, 1).getStatusCodeValue()).isEqualTo(200);
        assertThat(userStatus(aliceId)).isEqualTo(1);
        assertLoginStatus("disalice", "123456", 200);
        // 重新启用后清理禁用标记，原未过期 JWT 恢复正常访问
        assertThat(getWithToken("/api/user/profile", alice).getStatusCodeValue()).isEqualTo(200);
    }

    // ------------------------------------------------------------------
    // 4. 自保护、非法 status、404 与其它管理员账号
    // ------------------------------------------------------------------

    @Test
    void selfProtectionAndValidationBoundaries() throws Exception {
        String admin = adminToken();
        long adminId = userIdOf("admin");

        // 自保护：管理员禁止禁用 / 启用自己（GDD FR-ADMIN-USER-01 禁止对自身执行禁用 / 启用）
        ResponseEntity<String> disableSelf = putStatus(admin, adminId, 0);
        assertErrorEnvelope(disableSelf, 400);
        assertThat(body(disableSelf).path("message").asText()).contains("自身");
        assertThat(userStatus(adminId)).isEqualTo(1);
        assertErrorEnvelope(putStatus(admin, adminId, 1), 400);
        assertThat(userStatus(adminId)).isEqualTo(1);
        // 自保护拒绝后原 token 仍可用
        assertThat(getWithToken("/api/admin/user/page", admin).getStatusCodeValue()).isEqualTo(200);

        // 非法 status：2 / -1 / 缺失 / 非数字 → 400
        String bob = registerAndLogin("valbob", "123456");
        assertThat(bob).isNotBlank();
        long bobId = userIdOf("valbob");
        assertErrorEnvelope(putJson("/api/admin/user/" + bobId + "/status", "{\"status\":2}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/user/" + bobId + "/status", "{\"status\":-1}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/user/" + bobId + "/status", "{}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/user/" + bobId + "/status", "{\"status\":\"abc\"}", admin), 400);
        assertThat(userStatus(bobId)).isEqualTo(1);

        // 目标不存在 / 已逻辑删除 → 404
        assertErrorEnvelope(putStatus(admin, 999999L, 0), 404);
        long deletedId = insertKey("INSERT INTO `user` (username, password, nickname, role, status, deleted) "
                + "VALUES ('ghost', 'x', '幽灵', 'USER', 1, 1)");
        assertErrorEnvelope(putStatus(admin, deletedId, 0), 404);

        // 文档未禁止禁用其他 ADMIN 账号：仅自保护，可禁用另一管理员
        long admin2Id = insertKey("INSERT INTO `user` (username, password, nickname, role, status, deleted) "
                + "VALUES ('admin2', 'x', '二号管理员', 'ADMIN', 1, 0)");
        assertThat(putStatus(admin, admin2Id, 0).getStatusCodeValue()).isEqualTo(200);
        assertThat(userStatus(admin2Id)).isZero();
        // 清理额外 ADMIN，避免污染共享测试底座（底座只清非 ADMIN 用户）
        jdbc.update("DELETE FROM `user` WHERE id = ?", admin2Id);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private ResponseEntity<String> putStatus(String adminToken, long targetId, Integer status) {
        HttpHeaders headers = bearerHeaders(adminToken);
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        String json = status == null ? "{}" : "{\"status\":" + status + "}";
        return rest.exchange("/api/admin/user/" + targetId + "/status", HttpMethod.PUT,
                new HttpEntity<>(json, headers), String.class);
    }

    private int userStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM `user` WHERE id = ?", Integer.class, id);
    }

    private void assertLoginStatus(String username, String password, int expected) throws Exception {
        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", null);
        assertThat(login.getStatusCodeValue()).isEqualTo(expected);
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private java.util.List<Long> idsOf(JsonNode array) {
        java.util.List<Long> ids = new java.util.ArrayList<>();
        for (JsonNode n : array) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }
}