package com.travelshare.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JwtInterceptor 公开读白名单规则测试：直接驱动 preHandle，不依赖具体业务 Controller 是否已实施。
 */
class JwtInterceptorWhitelistTest {

    private JwtInterceptor interceptor;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("jwt-interceptor-whitelist-test-secret-key-2026-0123456789");
        properties.setExpireHours(2);
        jwtUtil = new JwtUtil(properties);
        jwtUtil.init();
        interceptor = new JwtInterceptor(jwtUtil, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        LoginUserContext.clear();
    }

    private MockHttpServletResponse dispatch(String method, String path, String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        interceptor.preHandle(request, response, new Object());
        return response;
    }

    private int statusOf(String method, String path) throws Exception {
        return dispatch(method, path, null).getStatus();
    }

    @Test
    void publicReadPathsAllowAnonymous() throws Exception {
        assertThat(statusOf("GET", "/api/ping")).isEqualTo(200);
        assertThat(statusOf("POST", "/api/auth/login")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/destination/list")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/home/carousel")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/article/page")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/article/123")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/comment")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/comment/456")).isEqualTo(200);
        assertThat(statusOf("GET", "/api/tag/list")).isEqualTo(200);
    }

    @Test
    void articlePublicAccessIsTightenedToPageAndNumericDetailOnly() throws Exception {
        assertThat(statusOf("GET", "/api/article")).isEqualTo(401);
        assertThat(statusOf("GET", "/api/article/abc")).isEqualTo(401);
        assertThat(statusOf("GET", "/api/article/123/edit")).isEqualTo(401);
        assertThat(statusOf("GET", "/api/article/page/extra")).isEqualTo(401);
        assertThat(statusOf("GET", "/api/article/123a")).isEqualTo(401);
        // P1-1：作者编辑态专属详情属登录档，不在公开白名单内
        assertThat(statusOf("GET", "/api/article/mine/123")).isEqualTo(401);
    }

    @Test
    void articleWriteMethodsStillRequireLogin() throws Exception {
        assertThat(statusOf("POST", "/api/article/page")).isEqualTo(401);
        assertThat(statusOf("POST", "/api/article")).isEqualTo(401);
        assertThat(statusOf("PUT", "/api/article/123")).isEqualTo(401);
        assertThat(statusOf("DELETE", "/api/article/123")).isEqualTo(401);
    }

    @Test
    void commentAndTagWritesOrUnlistedPathsRequireLogin() throws Exception {
        assertThat(statusOf("POST", "/api/comment")).isEqualTo(401);
        assertThat(statusOf("DELETE", "/api/comment/456")).isEqualTo(401);
        assertThat(statusOf("GET", "/api/tag/list/all")).isEqualTo(401);
        assertThat(statusOf("POST", "/api/tag/list")).isEqualTo(401);
    }

    @Test
    void destinationAndHomeOnlyOpenForGet() throws Exception {
        assertThat(statusOf("POST", "/api/destination/list")).isEqualTo(401);
        assertThat(statusOf("PUT", "/api/destination/1")).isEqualTo(401);
        assertThat(statusOf("POST", "/api/home/carousel")).isEqualTo(401);
    }

    @Test
    void publicPathStillParsesValidTokenAndTreatsInvalidTokenAsGuest() throws Exception {
        String valid = jwtUtil.generateToken(7L, "USER");

        dispatch("GET", "/api/article/page", valid);
        assertThat(LoginUserContext.get()).isNotNull();
        assertThat(LoginUserContext.get().getUserId()).isEqualTo(7L);

        LoginUserContext.clear();
        MockHttpServletResponse response = dispatch("GET", "/api/article/page", "not-a-jwt");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(LoginUserContext.get()).isNull();
    }
}