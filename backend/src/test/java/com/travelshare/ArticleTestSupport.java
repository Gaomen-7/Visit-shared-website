package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 攻略读路径测试的造数助手：只做 JDBC 插入，不绕过 HTTP 断言。
 * 造数后所有判据仍从 HTTP 响应观察，接缝保持为 1。
 */
abstract class ArticleTestSupport extends IntegrationTestBase {

    protected static final int DRAFT = 0;
    protected static final int PENDING = 1;
    protected static final int APPROVED = 2;
    protected static final int REJECTED = 3;
    protected static final int OFF = 4;

    /** 前台可见的默认夹具：目的地 1、3 天、1000 元、零计数。 */
    protected long insertApproved(long userId, String title, String createTime) {
        return insertArticle(userId, 1L, title, "正文内容", "正文内容", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, createTime);
    }

    /** 指定目的地的前台可见夹具（目的地删除保护用例：验证「仍挂着未删除攻略」）。 */
    protected long insertApprovedAt(long userId, long destinationId, String title) {
        return insertArticle(userId, destinationId, title, "正文内容", "正文内容", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
    }

    /** 指定状态的默认夹具，用于可见性判据。 */
    protected long insertWithStatus(long userId, String title, int status, String rejectReason) {
        return insertArticle(userId, 1L, title, "正文内容", "正文内容", null,
                null, null, status, rejectReason, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
    }

    protected long insertArticle(long userId, Long destinationId, String title,
                                 String content, String contentText, String coverImg,
                                 Integer days, Integer cost, int status, String rejectReason,
                                 int deleted, int viewCount, int likeCount, int collectCount,
                                 int commentCount, String createTime) {
        jdbc.update("INSERT INTO article (user_id, destination_id, title, content, content_text,"
                        + " cover_img, days, cost, view_count, like_count, collect_count, comment_count,"
                        + " status, reject_reason, deleted, create_time)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, destinationId, title, content, contentText, coverImg, days, cost,
                viewCount, likeCount, collectCount, commentCount, status, rejectReason, deleted, createTime);
        return jdbc.queryForObject("SELECT id FROM article WHERE title = ?", Long.class, title);
    }

    protected void associateTag(long articleId, long tagId) {
        jdbc.update("INSERT INTO article_tag (article_id, tag_id) VALUES (?, ?)", articleId, tagId);
    }

    /** 注册并返回用户 id（口令统一 123456）。 */
    protected long registerUser(String username) throws Exception {
        registerAndLogin(username, "123456");
        return userIdOf(username);
    }

    // ---------------------------------------------------------- 写侧 HTTP 助手

    /** 构造发布 / 编辑请求体；null 字段照常序列化，便于验证「可空」语义。 */
    protected String articleJson(String action, String title, Long destinationId, List<Long> tagIds,
                                 String coverImg, String content, Integer days, Integer cost)
            throws Exception {
        return articleJson(action, title, destinationId, tagIds, coverImg, content, days, cost, null);
    }

    protected String articleJson(String action, String title, Long destinationId, List<Long> tagIds,
                                 String coverImg, String content, Integer days, Integer cost,
                                 Integer expectedStatus) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("action", action);
        body.put("title", title);
        body.put("destinationId", destinationId);
        body.put("tagIds", tagIds);
        body.put("coverImg", coverImg);
        body.put("content", content);
        body.put("days", days);
        body.put("cost", cost);
        body.put("expectedStatus", expectedStatus);
        return objectMapper.writeValueAsString(body);
    }

    /** 提交档的合法完整表单：目的地 1、标签 [1]、有封面、正文、天数与花费。 */
    protected String validSubmitJson(String title, String content, String action) throws Exception {
        return articleJson(action, title, 1L, List.of(1L), "/uploads/cover.png", content, 3, 1000);
    }

    protected ResponseEntity<String> postArticle(String json, String token) {
        return postJson("/api/article", json, token);
    }

    protected ResponseEntity<String> putArticle(long id, String json, String token) {
        return putJson("/api/article/" + id, json, token);
    }

    protected ResponseEntity<String> deleteArticle(long id, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange("/api/article/" + id, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    /** 通过 POST 发布并断言成功，返回新 id。 */
    protected long publish(long userId, String json, boolean submit) throws Exception {
        ResponseEntity<String> response = postArticle(json, tokenOf(userId));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("status").asInt()).isEqualTo(submit ? PENDING : DRAFT);
        return data.path("id").asLong();
    }

    /** 测试里按 username 找 token 太绕；注册时把 token 与 userId 一起记账。 */
    private final Map<Long, String> tokens = new LinkedHashMap<>();

    protected long registerWithToken(String username) throws Exception {
        String token = registerAndLogin(username, "123456");
        long userId = userIdOf(username);
        tokens.put(userId, token);
        return userId;
    }

    protected String tokenOf(long userId) {
        return tokens.get(userId);
    }

    protected int statusOf(long articleId) {
        return jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, articleId);
    }

    protected int countArticlesOf(long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM article WHERE user_id = ? AND deleted = 0",
                Integer.class, userId);
    }

    /** 管理员审核动作；每次现取 admin token，保持判据从 HTTP 观察。 */
    protected ResponseEntity<String> audit(long articleId, String action, String reason) throws Exception {
        return audit(articleId, action, reason, null);
    }

    protected ResponseEntity<String> audit(long articleId, String action, String reason,
                                           Integer expectedStatus) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", articleId);
        body.put("action", action);
        body.put("reason", reason);
        body.put("expectedStatus", expectedStatus);
        return putJson("/api/admin/article/audit", objectMapper.writeValueAsString(body), adminToken());
    }

    /** 前台列表（游客视角），query 形如 "?keyword=晨光" 或空串。 */
    protected JsonNode publicList(String query) throws Exception {
        String normalized = query != null && query.startsWith("?") ? query.substring(1) : query;
        URI uri = UriComponentsBuilder.fromPath("/api/article/page")
                .query(normalized).build().encode().toUri();
        ResponseEntity<String> response = rest.exchange(uri, HttpMethod.GET,
                new HttpEntity<>(new HttpHeaders()), String.class);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    protected List<Long> publicRecordIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }
}
