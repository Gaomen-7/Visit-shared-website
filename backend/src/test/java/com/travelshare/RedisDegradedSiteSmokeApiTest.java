package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

/**
 * 票 04：全站降级终验 —— 「Redis 是加速器，不是依赖件」的行为面证据，也是 NFR-06 断网可演示的同型证据。
 *
 * <p>Redis 指向坏地址（连接失败）期间：游客四区块、注册登录、发布、点赞 / 收藏 / 评论、
 * 后台治理动作全部照常 200。
 */
@TestPropertySource(properties = "spring.redis.port=1")
class RedisDegradedSiteSmokeApiTest extends HomeCacheTestSupport {

    @Test
    void wholeSiteWorksWithoutRedis() throws Exception {
        // 注册与登录。
        String token = registerAndLogin("smoke_user", "123456");
        long userId = userIdOf("smoke_user");
        assertThat(getWithToken("/api/user/profile", token).getStatusCodeValue()).isEqualTo(200);

        // 游客四区块照常显示（先造 8 条前台可见攻略，热门/最新两个区块才有完整条数）。
        for (int i = 1; i <= 8; i++) {
            insertApproved(userId, "降级冒烟-游客-" + i, "2026-10-01 09:00:00");
        }
        assertThat(getHome("/api/home/carousel").size()).isZero();
        assertThat(getHome("/api/home/article/hot").size()).isEqualTo(8);
        assertThat(getHome("/api/home/article/latest").size()).isEqualTo(8);
        assertThat(getHome("/api/home/destination/hot").size()).isGreaterThan(0);

        // 发布（组合提交）。
        ResponseEntity<String> created = postArticle(
                validSubmitJson("降级冒烟-攻略", "<p>正文</p>", "submit"), token);
        assertThat(created.getStatusCodeValue()).isEqualTo(200);
        long createdId = body(created).path("data").path("id").asLong();
        assertThat(statusOf(createdId)).isEqualTo(PENDING);

        // 点赞 / 收藏 / 评论（互动对象为前台可见攻略）。
        long approved = insertApproved(userId, "降级冒烟-可见攻略", "2026-10-01 09:00:00");
        assertThat(postJson("/api/like/" + approved, null, token).getStatusCodeValue()).isEqualTo(200);
        assertThat(postJson("/api/collect/" + approved, null, token).getStatusCodeValue()).isEqualTo(200);

        Map<String, Object> comment = new LinkedHashMap<>();
        comment.put("articleId", approved);
        comment.put("content", "降级冒烟评论");
        assertThat(postJson("/api/comment", objectMapper.writeValueAsString(comment), token)
                .getStatusCodeValue()).isEqualTo(200);

        // 后台治理动作。
        assertThat(getWithToken("/api/admin/user/page", adminToken()).getStatusCodeValue()).isEqualTo(200);
        assertThat(registerAndLogin("smoke_target", "123456")).isNotBlank();
        long targetId = userIdOf("smoke_target");
        assertThat(putJson("/api/admin/user/status",
                "{\"id\":" + targetId + ",\"status\":0}", adminToken()).getStatusCodeValue()).isEqualTo(200);
        assertThat(putJson("/api/admin/user/password/reset",
                "{\"id\":" + targetId + "}", adminToken()).getStatusCodeValue()).isEqualTo(200);
    }
}
