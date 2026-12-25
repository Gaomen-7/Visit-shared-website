package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelshare.cache.CacheKeys;

/**
 * P1-3 热点缓存 + 禁用账号即时踢下线集成测试（真实本地 Redis database 1 + travelshare:test: 前缀）。
 *
 * <p>覆盖：
 * <ul>
 *   <li>首页四区块 + 后台看板总览/charts 读后落缓存（key 存在且 TTL > 0）、缓存命中不回源、写后主动失效并立刻返回最新值；</li>
 *   <li>失效矩阵：轮播 / 目的地 / 标签 / 作者写 / 互动（赞藏取消）/ 详情浏览自增 / 后台审核上下架 / 注册；</li>
 *   <li>管理员禁用账号后写 {@code auth:disabled:{userId}}（TTL ≥ JWT 有效期），多端旧 JWT 立即 401 踢下线，
 *       重新启用后删除标记并恢复访问。</li>
 * </ul>
 */
class RedisCacheAndAuthRevocationApiTest extends ReadApiTestSupport {

    private static final String CAROUSEL = "/api/home/carousel";
    private static final String DESTINATION_HOT = "/api/home/destination/hot";
    private static final String ARTICLE_LATEST = "/api/home/article/latest";
    private static final String ARTICLE_HOT = "/api/home/article/hot";
    private static final String OVERVIEW = "/api/admin/stats/overview";
    private static final String CHARTS_7 = "/api/admin/stats/charts?days=7";
    private static final String CHARTS_30 = "/api/admin/stats/charts?days=30";

    // ------------------------------------------------------------------
    // 1. 首页四区块 + 看板缓存命中、TTL 与写后主动失效
    // ------------------------------------------------------------------

    @Test
    void homeAndDashboardCachesHitWithTtlAndWritesEvict() throws Exception {
        String admin = adminToken();
        String author = registerAndLogin("cache_author", "123456");
        long authorId = userIdOf("cache_author");
        long dstId = insertDestination("缓存目的地");
        long tagId = insertTag("缓存标签");
        long articleId = insertArticle(authorId, dstId, "缓存攻略", "正文内容", 2, 0);
        linkTag(articleId, tagId);
        long carouselId = insertKey("INSERT INTO carousel (img_url, target_type, target_id, sort, status, deleted) "
                + "VALUES (?, ?, ?, ?, ?, ?)", "/uploads/202612/c1.jpg", "ARTICLE", articleId, 0, 1, 0);

        // 1.1 首读生成缓存：首页四区块 + 看板总览/charts(7|30) 共 7 个 key，均存在且 TTL > 0（默认 300s 内）
        assertThat(okData(ARTICLE_LATEST, null).size()).isEqualTo(1);
        okData(ARTICLE_HOT, null);
        okData(DESTINATION_HOT, null);
        okData(CAROUSEL, null);
        okData(OVERVIEW, admin);
        okData(CHARTS_7, admin);
        okData(CHARTS_30, admin);
        for (String key : new String[] {CacheKeys.HOME_CAROUSEL, CacheKeys.HOME_DESTINATION_HOT,
                CacheKeys.HOME_ARTICLE_LATEST, CacheKeys.HOME_ARTICLE_HOT, CacheKeys.ADMIN_STATS_OVERVIEW,
                CacheKeys.ADMIN_STATS_CHARTS_7, CacheKeys.ADMIN_STATS_CHARTS_30}) {
            assertCached(key);
        }

        // 1.2 缓存命中证明：绕过服务直接改库，接口仍返回缓存中的旧图（未回源）
        jdbc.update("UPDATE carousel SET img_url = ? WHERE id = ?", "/uploads/202612/bypass.jpg", carouselId);
        assertThat(getWithToken(CAROUSEL, null).getBody()).contains("/uploads/202612/c1.jpg")
                .doesNotContain("bypass.jpg");

        // 1.3 轮播修改（T1 写操作）→ 提交后删 home:carousel；再查立刻返回新图并重新回填
        assertThat(putJson("/api/admin/carousel/" + carouselId,
                "{\"imgUrl\":\"/uploads/202612/c2.jpg\",\"targetType\":\"ARTICLE\",\"targetId\":" + articleId
                        + ",\"sort\":0,\"status\":1}", admin).getStatusCodeValue()).isEqualTo(200);
        assertNotCached(CacheKeys.HOME_CAROUSEL);
        assertThat(getWithToken(CAROUSEL, null).getBody()).contains("/uploads/202612/c2.jpg")
                .doesNotContain("bypass.jpg");
        assertCached(CacheKeys.HOME_CAROUSEL);

        // 1.4 后台下架（T5）→ 失效 home:article:* + home:destination:hot + admin:stats:* 全部 6 键
        warmArticleContentCaches(admin);
        assertThat(putJson("/api/admin/article/" + articleId + "/off-shelf", "{\"rejectReason\":\"含违规内容\"}",
                admin).getStatusCodeValue()).isEqualTo(200);
        assertArticleContentEvicted();
        // 再次查询立刻返回最新：下架攻略不再出现在首页最新列表
        assertThat(getWithToken(ARTICLE_LATEST, null).getBody()).doesNotContain("缓存攻略");
        assertCached(CacheKeys.HOME_ARTICLE_LATEST);

        // 1.5 后台恢复上架（T5）→ 再次失效全部 6 键，恢复后攻略回到首页
        assertThat(putJson("/api/admin/article/" + articleId + "/restore", "{}", admin).getStatusCodeValue())
                .isEqualTo(200);
        assertArticleContentEvicted();
        assertThat(getWithToken(ARTICLE_HOT, null).getBody()).contains("缓存攻略");
        assertCached(CacheKeys.HOME_ARTICLE_HOT);

        // 1.6 点赞 / 取消赞 / 收藏 / 取消收藏（T4）→ 失效 home:article:hot + admin:stats:overview
        String liker = registerAndLogin("cache_liker", "123456");
        warmPair(admin);
        assertThat(postJson("/api/like/" + articleId, "{}", liker).getStatusCodeValue()).isEqualTo(200);
        assertPairEvicted();
        warmPair(admin);
        assertThat(exchangeDelete("/api/like/" + articleId, liker).getStatusCodeValue()).isEqualTo(200);
        assertPairEvicted();
        warmPair(admin);
        assertThat(postJson("/api/collect/" + articleId, "{}", liker).getStatusCodeValue()).isEqualTo(200);
        assertPairEvicted();
        warmPair(admin);
        assertThat(exchangeDelete("/api/collect/" + articleId, liker).getStatusCodeValue()).isEqualTo(200);
        assertPairEvicted();

        // 1.7 公开详情浏览量自增（T3）→ 失效 home:article:hot + admin:stats:overview，最新列表缓存不受影响
        warmPair(admin);
        assertThat(getWithToken(ARTICLE_LATEST, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken("/api/article/" + articleId, null).getStatusCodeValue()).isEqualTo(200);
        assertPairEvicted();
        assertCached(CacheKeys.HOME_ARTICLE_LATEST);

        // 1.8 目的地修改 → 失效 home:destination:hot + charts:7 / charts:30（overview 不在目的地失效范围）
        warmArticleContentCaches(admin);
        assertThat(putJson("/api/admin/destination/" + dstId,
                "{\"name\":\"缓存目的地改\",\"coverImg\":\"/uploads/202612/dst.jpg\",\"intro\":\"简介\",\"sort\":0}",
                admin).getStatusCodeValue()).isEqualTo(200);
        assertNotCached(CacheKeys.HOME_DESTINATION_HOT);
        assertNotCached(CacheKeys.ADMIN_STATS_CHARTS_7);
        assertNotCached(CacheKeys.ADMIN_STATS_CHARTS_30);
        assertCached(CacheKeys.ADMIN_STATS_OVERVIEW);

        // 1.9 标签修改 → 失效 charts:7 / charts:30（overview 保留）
        warmArticleContentCaches(admin);
        assertThat(putJson("/api/admin/tag/" + tagId, "{\"name\":\"缓存标签改\"}", admin).getStatusCodeValue())
                .isEqualTo(200);
        assertNotCached(CacheKeys.ADMIN_STATS_CHARTS_7);
        assertNotCached(CacheKeys.ADMIN_STATS_CHARTS_30);
        assertCached(CacheKeys.ADMIN_STATS_OVERVIEW);

        // 1.10 用户注册（M1）→ 失效 admin:stats:* 全部 3 键
        warmArticleContentCaches(admin);
        assertThat(postJson("/api/auth/register",
                "{\"username\":\"cache_newbie\",\"password\":\"123456\"}", null).getStatusCodeValue()).isEqualTo(200);
        assertNotCached(CacheKeys.ADMIN_STATS_OVERVIEW);
        assertNotCached(CacheKeys.ADMIN_STATS_CHARTS_7);
        assertNotCached(CacheKeys.ADMIN_STATS_CHARTS_30);
        assertCached(CacheKeys.HOME_ARTICLE_LATEST);

        // 1.11 作者发布草稿（T2 写入口）→ 失效首页攻略 + 热门目的地 + 看板全部 6 键
        warmArticleContentCaches(admin);
        assertThat(postJson("/api/article", "{\"action\":\"DRAFT\",\"title\":\"新草稿\"}", author)
                .getStatusCodeValue()).isEqualTo(200);
        assertArticleContentEvicted();

        // 1.12 红线：个人接口不进缓存（用户详情 / 个人中心列表不产生任何缓存键）
        assertThat(getWithToken("/api/user/profile", author).getStatusCodeValue()).isEqualTo(200);
        assertThat(redisTemplate.keys(cacheProperties.getKeyPrefix() + "*user*")).isEmpty();
        assertThat(redisTemplate.keys(cacheProperties.getKeyPrefix() + "*profile*")).isEmpty();
    }

    // ------------------------------------------------------------------
    // 2. 禁用账号即时踢下线闭环（多端旧 JWT 立即 401）
    // ------------------------------------------------------------------

    @Test
    void disabledAccountImmediateRevocationClosedLoop() throws Exception {
        String admin = adminToken();
        String token1 = registerAndLogin("revoke_user", "123456");
        long userId = userIdOf("revoke_user");
        // 模拟多端登录：同一账号第二台设备的未过期 JWT（JWT iat/exp 精确到秒，隔 1.1s 再登录确保签出不同 token）
        Thread.sleep(1100L);
        ResponseEntity<String> login2 = postJson("/api/auth/login",
                "{\"username\":\"revoke_user\",\"password\":\"123456\"}", null);
        assertThat(login2.getStatusCodeValue()).isEqualTo(200);
        String token2 = body(login2).path("data").path("token").asText();
        assertThat(token2).isNotBlank().isNotEqualTo(token1);

        // 禁用前：两枚 token 均可正常访问登录档接口
        assertThat(getWithToken("/api/user/profile", token1).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken("/api/user/profile", token2).getStatusCodeValue()).isEqualTo(200);
        assertThat(redisTemplate.hasKey(cacheProperties.getKeyPrefix() + "auth:disabled:" + userId)).isFalse();

        // 管理员禁用：落库成功 + 写入 auth:disabled:{userId}，TTL ≥ JWT 有效期（2h）
        assertThat(putJson("/api/admin/user/" + userId + "/status", "{\"status\":0}", admin).getStatusCodeValue())
                .isEqualTo(200);
        String flagKey = cacheProperties.getKeyPrefix() + CacheKeys.authDisabled(userId);
        assertThat(redisTemplate.hasKey(flagKey)).isTrue();
        Long ttlSeconds = redisTemplate.getExpire(flagKey, TimeUnit.SECONDS);
        assertThat(ttlSeconds).isNotNull().isGreaterThanOrEqualTo(2 * 3600L);

        // 旧 JWT 未过期，但立即被拦截：登录档 GET 与写接口都返回 401 + 禁用提示
        for (String token : new String[] {token1, token2}) {
            ResponseEntity<String> profile = getWithToken("/api/user/profile", token);
            assertErrorEnvelope(profile, 401);
            assertThat(body(profile).path("message").asText()).contains("账号已被禁用");

            ResponseEntity<String> like = postJson("/api/like/1", "{}", token);
            assertErrorEnvelope(like, 401);
            assertThat(body(like).path("message").asText()).contains("账号已被禁用");
        }
        // 公开档带禁用用户旧 token：按游客放行，不 401（公开首页仍可浏览）
        assertThat(getWithToken(ARTICLE_LATEST, token1).getStatusCodeValue()).isEqualTo(200);

        // 登录拦截保持原样：禁用账号仍 400「该账号已被禁用」
        ResponseEntity<String> blockedLogin = postJson("/api/auth/login",
                "{\"username\":\"revoke_user\",\"password\":\"123456\"}", null);
        assertErrorEnvelope(blockedLogin, 400);
        assertThat(body(blockedLogin).path("message").asText()).contains("禁用");

        // 管理员重新启用：删除标记，原未过期 JWT 恢复正常访问（200）
        assertThat(putJson("/api/admin/user/" + userId + "/status", "{\"status\":1}", admin).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(redisTemplate.hasKey(flagKey)).isFalse();
        assertThat(getWithToken("/api/user/profile", token1).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken("/api/user/profile", token2).getStatusCodeValue()).isEqualTo(200);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private JsonNode okData(String path, String token) throws Exception {
        ResponseEntity<String> response = getWithToken(path, token);
        assertThat(response.getStatusCodeValue()).as("GET " + path).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> exchangeDelete(String path, String token) {
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(bearerHeaders(token)), String.class);
    }

    private void warmArticleContentCaches(String admin) throws Exception {
        assertThat(getWithToken(ARTICLE_LATEST, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(ARTICLE_HOT, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(DESTINATION_HOT, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(OVERVIEW, admin).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(CHARTS_7, admin).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(CHARTS_30, admin).getStatusCodeValue()).isEqualTo(200);
        for (String key : CacheKeys.ARTICLE_CONTENT) {
            assertCached(key);
        }
    }

    private void assertArticleContentEvicted() {
        for (String key : CacheKeys.ARTICLE_CONTENT) {
            assertNotCached(key);
        }
    }

    private void warmPair(String admin) throws Exception {
        assertThat(getWithToken(ARTICLE_HOT, null).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(OVERVIEW, admin).getStatusCodeValue()).isEqualTo(200);
        assertCached(CacheKeys.HOME_ARTICLE_HOT);
        assertCached(CacheKeys.ADMIN_STATS_OVERVIEW);
    }

    private void assertPairEvicted() {
        assertNotCached(CacheKeys.HOME_ARTICLE_HOT);
        assertNotCached(CacheKeys.ADMIN_STATS_OVERVIEW);
    }

    private void assertCached(String logicalKey) {
        String fullKey = cacheProperties.getKeyPrefix() + logicalKey;
        assertThat(redisTemplate.hasKey(fullKey)).as("缓存键应存在: " + fullKey).isTrue();
        Long ttl = redisTemplate.getExpire(fullKey, TimeUnit.SECONDS);
        assertThat(ttl).as("TTL 应大于 0: " + fullKey).isNotNull().isPositive();
        assertThat(ttl).as("TTL 不超过配置值: " + fullKey).isLessThanOrEqualTo(cacheProperties.getTtlSeconds());
    }

    private void assertNotCached(String logicalKey) {
        String fullKey = cacheProperties.getKeyPrefix() + logicalKey;
        assertThat(redisTemplate.hasKey(fullKey)).as("缓存键应已被清除: " + fullKey).isFalse();
    }
}