package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelshare.cache.CacheProperties;

/**
 * 后端测试底座：真实启动的应用 + 真实 HTTP + 真 MySQL（独立库 travel_share_test）。
 *
 * <p>不启用测试事务：HTTP 请求在服务端线程执行，测试线程的 {@code @Transactional} 回滚不到它，
 * 那样写只会制造「已回滚」的错觉。这里改为每个测试前清空全部业务表、保留 admin 种子——
 * 效果等价（测试库可反复全量重跑），且不会污染开发库。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    private static final Logger log = LoggerFactory.getLogger(IntegrationTestBase.class);

    protected static final String ADMIN_USERNAME = "admin";
    protected static final String ADMIN_PASSWORD = "admin123";

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected StringRedisTemplate redisTemplate;

    @Autowired
    protected CacheProperties cacheProperties;

    /**
     * 清理测试前缀缓存（P1-3）：测试独占 Redis database 1 + travelshare:test: 前缀，
     * 每用例前清空避免脏缓存串味——例如 SeedSqlValidationTest 直接重导 seed.sql 与各用例
     * 直接 jdbc 改库都绕过了写接口的主动失效。
     */
    @BeforeEach
    void resetRedisCache() {
        try {
            Set<String> keys = redisTemplate.keys(cacheProperties.getKeyPrefix() + "*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (Exception e) {
            log.warn("清理测试 Redis 缓存失败（缓存层 fail-open，不影响数据库清理）：{}", e.getMessage());
        }
    }

    @BeforeEach
    void resetDatabase() {
        // 按引用安全顺序清空：先关联/从属表，后主表，最后清非 ADMIN 用户（admin 种子保留）。
        jdbc.update("DELETE FROM article_tag");
        jdbc.update("DELETE FROM like_record");
        jdbc.update("DELETE FROM collect_record");
        jdbc.update("DELETE FROM comment");
        jdbc.update("DELETE FROM article");
        jdbc.update("DELETE FROM carousel");
        jdbc.update("DELETE FROM tag");
        jdbc.update("DELETE FROM destination");
        jdbc.update("DELETE FROM user WHERE role <> 'ADMIN'");
        // 默认的 HttpURLConnection 在「流式 multipart + 401」时抛 HttpRetryException，换成 Apache HttpClient。
        rest.getRestTemplate().setRequestFactory(new HttpComponentsClientHttpRequestFactory());
    }

    protected HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    protected HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    protected ResponseEntity<String> postJson(String path, String json, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(json, headers), String.class);
    }

    protected ResponseEntity<String> putJson(String path, String json, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(json, headers), String.class);
    }

    protected ResponseEntity<String> getWithToken(String path, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    protected JsonNode body(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    /** 注册并登录，返回 token；注册失败直接让测试失败。 */
    protected String registerAndLogin(String username, String password) throws Exception {
        ResponseEntity<String> register = postJson("/api/auth/register",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", null);
        assertThat(register.getStatusCodeValue()).isEqualTo(200);

        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", null);
        assertThat(login.getStatusCodeValue()).isEqualTo(200);
        return body(login).path("data").path("token").asText();
    }

    protected String adminToken() throws Exception {
        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"username\":\"" + ADMIN_USERNAME + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}", null);
        assertThat(login.getStatusCodeValue()).isEqualTo(200);
        return body(login).path("data").path("token").asText();
    }

    protected long userIdOf(String username) {
        return jdbc.queryForObject("SELECT id FROM user WHERE username = ?", Long.class, username);
    }

    protected void assertErrorEnvelope(ResponseEntity<String> response, int expectedStatus) throws Exception {
        assertThat(response.getStatusCodeValue()).isEqualTo(expectedStatus);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(expectedStatus);
        assertThat(json.path("message").asText()).isNotBlank();
        assertThat(json.path("data").isNull() || json.path("data").isMissingNode()).isTrue();
    }
}
