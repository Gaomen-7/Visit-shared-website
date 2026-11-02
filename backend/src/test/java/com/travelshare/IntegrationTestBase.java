package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 后端测试底座：真实启动的应用 + 真实 HTTP + 真 MySQL（独立库 travel_share_test）。
 *
 * <p>不启用测试事务：HTTP 请求在服务端线程执行，测试线程的 {@code @Transactional} 回滚不到它，
 * 那样写只会制造「已回滚」的错觉。这里改为每个测试前清掉注册用户，保留 admin 种子——
 * 效果等价（测试库可反复全量重跑），且不会污染开发库。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final String ADMIN_USERNAME = "admin";
    protected static final String ADMIN_PASSWORD = "admin123";

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ObjectMapper objectMapper;

    /**
     * Redis 测试库（逻辑库 1，见 application-test.yml）。降级用例（指向坏地址）里
     * flush 会失败，但那些用例本来就不依赖缓存状态，静默跳过即可。
     */
    @Autowired
    protected StringRedisTemplate redisTemplate;

    /**
     * 每个测试前清掉测试侧产生的数据，保留可复用的基础种子（admin、目的地、标签）。
     *
     * <p>种子攻略依赖种子作者用户，而作者用户与其他测试用户同属 USER 角色、无法按角色区分；
     * 因此攻略与关联行一并清空，测试用自己的夹具造数——这样列表/排序/分页断言不会被种子条数干扰。
     * 自造用户（含被角色分配升为 ADMIN 的）也按 username 清掉，只留 admin 种子。
     */
    @BeforeEach
    void resetTestData() {
        // 互动记录表先于 article / user 清空（逻辑上它们引用这两张表）。
        jdbc.update("DELETE FROM comment");
        jdbc.update("DELETE FROM like_record");
        jdbc.update("DELETE FROM collect_record");
        jdbc.update("DELETE FROM article_tag");
        // 轮播管理用例自造的轮播行全清（种子轮播由 SeedIntegrityApiTest 重放脚本时重建）。
        jdbc.update("DELETE FROM carousel");
        jdbc.update("DELETE FROM article");
        // 标签管理用例自造的标签行清掉；种子标签（显式 id 1–10）保留可复用。
        // 种子用显式 id，自增从 11 起，故按 id 断档清理不会误删基线。
        jdbc.update("DELETE FROM tag WHERE id > 10");
        // 目的地管理用例自造的目的地行清掉；种子目的地（显式 id 1–7）保留可复用。
        jdbc.update("DELETE FROM destination WHERE id > 7");
        // 只保留 admin 种子账号：角色分配用例会把自造用户升为 ADMIN，
        // 按角色筛选清不掉它们，改按 username 只留种子管理员。
        jdbc.update("DELETE FROM user WHERE username <> 'admin'");
        // 默认的 HttpURLConnection 在「流式 multipart + 401」时抛 HttpRetryException，换成 Apache HttpClient。
        rest.getRestTemplate().setRequestFactory(new HttpComponentsClientHttpRequestFactory());
        resetRedis();
    }

    /** 清空 Redis 测试逻辑库：token 登记与黑名单不跨用例残留。 */
    private void resetRedis() {
        try (RedisConnection connection = redisTemplate.getConnectionFactory().getConnection()) {
            connection.flushDb();
        } catch (RuntimeException ignored) {
            // 降级用例（Redis 指向坏地址）的预期路径。
        }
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

    /** 已注册账号再次登录，返回新 token；登录失败直接让测试失败。 */
    protected String login(String username, String password) throws Exception {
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
