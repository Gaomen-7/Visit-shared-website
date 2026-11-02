package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelshare.common.JwtUtil;
import com.travelshare.common.JwtInterceptor;
import com.travelshare.common.LoginUserContext;

class AuthorizationApiTest extends IntegrationTestBase {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private JwtInterceptor jwtInterceptor;

    @Test
    void publicPathAllowsAnonymous() throws Exception {
        assertThat(getWithToken("/api/ping", null).getStatusCodeValue()).isEqualTo(200);
    }

    @Test
    void loginPathRejectsAnonymousWith401() throws Exception {
        assertErrorEnvelope(getWithToken("/api/user/profile", null), 401);
    }

    /**
     * 三档断言挂在真实管理接口（票 02：用户分页端点）上，不再依赖临时探针。
     */
    @Test
    void adminPathRejectsAnonymousWith401UserWith403AndAllowsAdminWith200() throws Exception {
        assertErrorEnvelope(getWithToken("/api/admin/user/page", null), 401);

        String userToken = registerAndLogin("normaluser", "123456");
        assertErrorEnvelope(getWithToken("/api/admin/user/page", userToken), 403);

        ResponseEntity<String> allowed = getWithToken("/api/admin/user/page", adminToken());
        assertThat(allowed.getStatusCodeValue()).isEqualTo(200);
        JsonNode payload = body(allowed);
        assertThat(payload.path("code").asInt()).isEqualTo(200);
        assertThat(payload.path("message").asText()).isEqualTo("success");
        assertThat(payload.path("data").path("records").isArray()).isTrue();
    }

    /** 探针退役：临时路径不存在，ADMIN 访问同样 404。 */
    @Test
    void adminProbeEndpointIsRetired() throws Exception {
        assertThat(getWithToken("/api/admin/ping", adminToken()).getStatusCodeValue()).isEqualTo(404);
    }

    /**
     * 票 01：首页白名单改逐条枚举后，home 前缀下未枚举的路径默认落入登录档（fail-closed）。
     * 无 token 在拦截器就被拒（401 统一信封），带 token 才走到路由层（路径不存在 → 404）。
     */
    @Test
    void unlistedHomePathFallsIntoLoginTier() throws Exception {
        assertErrorEnvelope(getWithToken("/api/home/probe", null), 401);
        assertThat(getWithToken("/api/home/probe", registerAndLogin("home_probe_user", "123456"))
                .getStatusCodeValue()).isEqualTo(404);
    }

    /** 票 01 关键回归：逐条枚举的四条既有首页接口仍公开——游客、USER、ADMIN 三种身份全部 200。 */
    @Test
    void enumeratedHomePathsStayPublicForGuestUserAndAdmin() throws Exception {
        List<String> publicHomePaths = List.of(
                "/api/home/carousel",
                "/api/home/article/hot",
                "/api/home/article/latest",
                "/api/home/destination/hot");
        String userToken = registerAndLogin("home_whitelist_user", "123456");
        String adminToken = adminToken();

        for (String path : publicHomePaths) {
            assertThat(getWithToken(path, null).getStatusCodeValue()).isEqualTo(200);
            assertThat(getWithToken(path, userToken).getStatusCodeValue()).isEqualTo(200);
            assertThat(getWithToken(path, adminToken).getStatusCodeValue()).isEqualTo(200);
        }
    }

    @Test
    void tamperedSignatureIsRejectedWith401() throws Exception {
        String token = registerAndLogin("tamperuser", "123456");
        assertErrorEnvelope(getWithToken("/api/user/profile", token + "x"), 401);
    }

    @Test
    void expiredTokenIsRejectedWith401() throws Exception {
        registerAndLogin("expireduser", "123456");
        String expired = jwtUtil.generateToken(userIdOf("expireduser"), "USER", -60_000L);
        assertErrorEnvelope(getWithToken("/api/user/profile", expired), 401);
    }

    /**
     * 本模块唯一一处白盒测试：ThreadLocal 清理无法用纯 HTTP 稳定复现（HTTP 客户端看不到线程池状态），
     * 只能直接驱动拦截器 afterCompletion 后断言上下文已空。例外理由已登记在 spec 的测试决策中。
     */
    @Test
    void threadLocalContextIsClearedAfterRequestEvenOnException() throws Exception {
        String token = registerAndLogin("ctxuser", "123456");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/profile");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(jwtInterceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(LoginUserContext.get()).isNotNull();
        assertThat(LoginUserContext.get().getUserId()).isEqualTo(userIdOf("ctxuser"));

        jwtInterceptor.afterCompletion(request, response, new Object(), new RuntimeException("boom"));
        assertThat(LoginUserContext.get()).isNull();
    }
}
