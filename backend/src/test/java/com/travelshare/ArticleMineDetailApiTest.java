package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 作者编辑态专属详情接口 GET /api/article/mine/{id} 集成测试（P1-1）。
 *
 * <p>覆盖：游客 401（登录档，不扩白名单）、非本人 403、不存在 / 已逻辑删除 404、
 * 本人五态（草稿 / 待审 / 已通过 / 已驳回 / 已下架）均可读且字段与标签完整、
 * 严格只读（连续读取 view_count 与 update_time 均不变）、公开详情接口仍按 FR-ART-04 自增浏览量。
 */
class ArticleMineDetailApiTest extends ReadApiTestSupport {

    private static final String MINE = "/api/article/mine/";

    // ------------------------------------------------------------------
    // 1. 鉴权：登录档（游客 / 无效 Token → 401）
    // ------------------------------------------------------------------

    @Test
    void guestWithoutValidTokenGets401() throws Exception {
        String authorToken = registerAndLogin("mine1", "123456");
        long authorId = userIdOf("mine1");
        long dst = insertDestination("鉴权目的地");
        long id = insertArticle(authorId, dst, "草稿", "草稿正文", 0, 0);

        assertErrorEnvelope(getWithToken(MINE + id, null), 401);
        assertErrorEnvelope(getWithToken(MINE + id, "not-a-jwt"), 401);
        // 带上本人有效 Token 可正常读取
        assertThat(getWithToken(MINE + id, authorToken).getStatusCodeValue()).isEqualTo(200);
    }

    // ------------------------------------------------------------------
    // 2. 隔离：非本人 403、不存在或已删 404
    // ------------------------------------------------------------------

    @Test
    void otherUserGets403AndMissingOrDeletedGets404() throws Exception {
        String authorToken = registerAndLogin("mine2", "123456");
        long authorId = userIdOf("mine2");
        String otherToken = registerAndLogin("mine2b", "123456");
        long dst = insertDestination("隔离目的地");
        LocalDateTime fixed = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

        long approved = insertArticle(authorId, dst, "通过态", "<p>通过正文</p>", "通过正文", 3, 1000,
                5, 0, 0, 0, 2, 0, fixed);
        long draft = insertArticle(authorId, dst, "草稿", "<p>草稿正文</p>", "草稿正文", 3, 1000,
                5, 0, 0, 0, 0, 0, fixed);
        long deletedApproved = insertArticle(authorId, dst, "已删通过态", "<p>已删正文</p>", "已删正文", 3, 1000,
                5, 0, 0, 0, 2, 1, fixed);
        long deletedDraft = insertArticle(authorId, dst, "已删草稿", "<p>已删草稿正文</p>", "已删草稿正文", 3, 1000,
                5, 0, 0, 0, 0, 1, fixed);

        // 其他登录用户：无论通过态还是非通过态，读别人的攻略一律 403
        assertErrorEnvelope(getWithToken(MINE + approved, otherToken), 403);
        assertErrorEnvelope(getWithToken(MINE + draft, otherToken), 403);
        // 非本人且原攻略未删：403 且不泄露正文
        assertThat(getWithToken(MINE + approved, otherToken).getBody()).doesNotContain("通过正文");

        // 不存在 → 404
        assertErrorEnvelope(getWithToken(MINE + "999999", authorToken), 404);

        // 已逻辑删除 → 本人与其他登录用户均 404
        assertErrorEnvelope(getWithToken(MINE + deletedApproved, authorToken), 404);
        assertErrorEnvelope(getWithToken(MINE + deletedApproved, otherToken), 404);
        assertErrorEnvelope(getWithToken(MINE + deletedDraft, authorToken), 404);

        // 403 与 404 均未扰动任何计数
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, approved))
                .isEqualTo(5);
    }

    // ------------------------------------------------------------------
    // 3. 本人五态均可读，字段与标签完整
    // ------------------------------------------------------------------

    @Test
    void authorReadsOwnAllFiveStatesWithCompleteFieldsAndTags() throws Exception {
        String authorToken = registerAndLogin("mine3", "123456");
        long authorId = userIdOf("mine3");
        long dst = insertDestination("五态目的地");
        long tag1 = insertTag("徒步");
        long tag2 = insertTag("美食");
        long deletedTag = insertTag("已逻辑删标签", 1);
        LocalDateTime fixed = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

        long[] ids = {
                insertArticle(authorId, dst, "草稿态", "<p>草稿<strong>正文</strong></p>", "草稿正文", 2, 800,
                        7, 1, 2, 3, 0, 0, fixed),
                insertArticle(authorId, dst, "待审态", "<p>待审正文</p>", "待审正文", 3, 900,
                        7, 1, 2, 3, 1, 0, fixed),
                insertArticle(authorId, dst, "通过态", "<p>通过正文</p>", "通过正文", 4, 1000,
                        7, 1, 2, 3, 2, 0, fixed),
                insertArticle(authorId, dst, "驳回态", "<p>驳回正文</p>", "驳回正文", 5, 1100,
                        7, 1, 2, 3, 3, 0, fixed),
                insertArticle(authorId, dst, "下架态", "<p>下架正文</p>", "下架正文", 6, 1200,
                        7, 1, 2, 3, 4, 0, fixed)
        };
        String[] titles = {"草稿态", "待审态", "通过态", "驳回态", "下架态"};
        int[] costs = {800, 900, 1000, 1100, 1200};
        int[] days = {2, 3, 4, 5, 6};
        for (int i = 0; i < ids.length; i++) {
            linkTag(ids[i], tag1);
            linkTag(ids[i], tag2);
            linkTag(ids[i], deletedTag);
        }
        jdbc.update("UPDATE article SET reject_reason = ? WHERE id = ?", "正文含广告推广与联系方式，请修改后重新提交",
                ids[3]);
        jdbc.update("UPDATE article SET reject_reason = ? WHERE id = ?", "封面及正文图片涉嫌侵权，已下架", ids[4]);

        for (int i = 0; i < ids.length; i++) {
            long id = ids[i];
            ResponseEntity<String> resp = getWithToken(MINE + id, authorToken);
            assertThat(resp.getStatusCodeValue()).isEqualTo(200);
            JsonNode data = body(resp).path("data");

            assertThat(data.path("id").asLong()).isEqualTo(id);
            assertThat(data.path("title").asText()).isEqualTo(titles[i]);
            assertThat(data.path("content").asText()).contains("<p>").contains("正文");
            assertThat(data.path("coverImg").asText()).isEqualTo(DEFAULT_COVER);
            assertThat(data.path("destinationId").asLong()).isEqualTo(dst);
            assertThat(data.path("destinationName").asText()).isEqualTo("五态目的地");
            assertThat(data.path("authorId").asLong()).isEqualTo(authorId);
            assertThat(data.path("days").asInt()).isEqualTo(days[i]);
            assertThat(data.path("cost").asInt()).isEqualTo(costs[i]);
            assertThat(data.path("viewCount").asInt()).isEqualTo(7);
            assertThat(data.path("likeCount").asInt()).isEqualTo(1);
            assertThat(data.path("collectCount").asInt()).isEqualTo(2);
            assertThat(data.path("commentCount").asInt()).isEqualTo(3);
            assertThat(data.path("status").asInt()).isEqualTo(i);
            assertThat(data.path("createTime").asText()).isEqualTo("2026-12-01 10:00:00");

            // 驳回 / 下架带出理由留痕，其余为 null
            if (i == 3) {
                assertThat(data.path("rejectReason").asText()).isEqualTo("正文含广告推广与联系方式，请修改后重新提交");
            } else if (i == 4) {
                assertThat(data.path("rejectReason").asText()).isEqualTo("封面及正文图片涉嫌侵权，已下架");
            } else {
                assertThat(data.path("rejectReason").isNull() || data.path("rejectReason").isMissingNode()).isTrue();
            }

            // 标签：仅未逻辑删除的两个，按 tag id ASC
            JsonNode tags = data.path("tags");
            assertThat(tags).hasSize(2);
            assertThat(tags.get(0).path("id").asLong()).isEqualTo(tag1);
            assertThat(tags.get(0).path("name").asText()).isEqualTo("徒步");
            assertThat(tags.get(1).path("id").asLong()).isEqualTo(tag2);
            assertThat(tags.get(1).path("name").asText()).isEqualTo("美食");

            // 绝不泄露账号敏感字段
            assertThat(data.path("password").isMissingNode()).isTrue();
            assertThat(data.path("username").isMissingNode()).isTrue();
            assertThat(resp.getBody()).doesNotContain("password");
        }
    }

    // ------------------------------------------------------------------
    // 4. 核心只读约束：编辑态读取不自增 view_count / 不动 update_time
    // ------------------------------------------------------------------

    @Test
    void repeatedMineReadsNeverIncrementViewCountOrTouchUpdateTime() throws Exception {
        String authorToken = registerAndLogin("mine4", "123456");
        long authorId = userIdOf("mine4");
        long dst = insertDestination("只读目的地");
        LocalDateTime fixed = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

        long approved = insertArticle(authorId, dst, "已通过只读", "<p>正文</p>", "正文", 3, 1000,
                10, 4, 5, 2, 2, 0, fixed);
        long draft = insertArticle(authorId, dst, "草稿只读", "<p>正文</p>", "正文", 3, 1000,
                0, 0, 0, 0, 0, 0, fixed);

        // 对本人已通过攻略连续读 2 次（+ 再读 1 次确认稳定）：viewCount 恒为库内 10，update_time 不变
        for (int round = 0; round < 3; round++) {
            ResponseEntity<String> resp = getWithToken(MINE + approved, authorToken);
            assertThat(resp.getStatusCodeValue()).isEqualTo(200);
            assertThat(body(resp).path("data").path("viewCount").asInt()).isEqualTo(10);
        }
        // 非通过态（草稿）同样 200 且不自增
        JsonNode draftData = body(getWithToken(MINE + draft, authorToken)).path("data");
        assertThat(draftData.path("status").asInt()).isZero();
        assertThat(draftData.path("viewCount").asInt()).isZero();

        // 库内 view_count 与 update_time 均原样未动
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, draft))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, approved))
                .isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT update_time FROM article WHERE id = ?", Timestamp.class, approved))
                .isEqualTo(Timestamp.valueOf(fixed));
        assertThat(jdbc.queryForObject("SELECT update_time FROM article WHERE id = ?", Timestamp.class, draft))
                .isEqualTo(Timestamp.valueOf(fixed));

        // 回归保护：公开详情 GET /api/article/{id}（FR-ART-04）行为原样，通过态仍 +1
        ResponseEntity<String> publicResp = getWithToken("/api/article/" + approved, authorToken);
        assertThat(publicResp.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(publicResp).path("data").path("viewCount").asInt()).isEqualTo(11);
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, approved))
                .isEqualTo(11);
        // 公开接口浏览同样不扰动 update_time
        assertThat(jdbc.queryForObject("SELECT update_time FROM article WHERE id = ?", Timestamp.class, approved))
                .isEqualTo(Timestamp.valueOf(fixed));
        // 公开详情对非通过态的非本人 / 游客仍 404
        assertErrorEnvelope(getWithToken("/api/article/" + draft, null), 404);
    }
}