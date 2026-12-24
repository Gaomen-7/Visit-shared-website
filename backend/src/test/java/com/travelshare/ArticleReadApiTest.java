package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 攻略读侧集成测试（FR-ART-02 / FR-ART-03 / FR-ART-04）。
 *
 * <p>覆盖：五态 + 删除可见性过滤、关键词只命中 title + content_text（富文本 HTML 词不误中）、
 * 组合筛选与花费区间、分页上限 50 与非法排序 400、最新 / 最热排序及破缺确定性、
 * 详情浏览量原子自增与回查、游客 / 登录用户互动态、非通过态作者预览（不计浏览量）与其余 404、
 * 详情装配作者 / 目的地 / 有效标签（已逻辑删标签不展示）。
 */
class ArticleReadApiTest extends ReadApiTestSupport {

    private static final String PAGE = "/api/article/page";

    // ------------------------------------------------------------------
    // 1. 可见性过滤（GDD §0.6）
    // ------------------------------------------------------------------

    @Test
    void listOnlyReturnsApprovedAndNotDeleted() throws Exception {
        String token = registerAndLogin("author1", "123456");
        long uid = userIdOf("author1");
        long dst = insertDestination("丽江");
        long approved = insertArticle(uid, dst, "通过态", "通过正文", 2, 0);
        insertArticle(uid, dst, "草稿", "草稿正文", 0, 0);
        insertArticle(uid, dst, "待审", "待审正文", 1, 0);
        insertArticle(uid, dst, "驳回", "驳回正文", 3, 0);
        insertArticle(uid, dst, "下架", "下架正文", 4, 0);
        insertArticle(uid, dst, "通过但已逻辑删", "已删正文", 2, 1);

        // 游客与登录用户都只见 status=2 AND deleted=0 的一条
        for (String tokenOrNull : Arrays.asList(null, token)) {
            ResponseEntity<String> resp = getWithToken(PAGE, tokenOrNull);
            assertThat(resp.getStatusCodeValue()).isEqualTo(200);
            JsonNode data = body(resp).path("data");
            assertThat(data.path("total").asLong()).isEqualTo(1);
            assertThat(data.path("pages").asLong()).isEqualTo(1);
            assertThat(data.path("records")).hasSize(1);
            assertThat(data.path("records").get(0).path("id").asLong()).isEqualTo(approved);
        }
    }

    // ------------------------------------------------------------------
    // 2. 关键词检索红线：只匹配 title + content_text
    // ------------------------------------------------------------------

    @Test
    void keywordSearchMatchesTitleAndPlainTextOnly() throws Exception {
        String token = registerAndLogin("author2", "123456");
        long uid = userIdOf("author2");
        long dst = insertDestination("丽江");
        long id = insertArticle(uid, dst, "丽江攻略",
                "<p><span class=\"tag-box\">丽江古城漫步</span></p>", "丽江古城漫步",
                3, 1500, 0, 0, 0, 0, 2, 0, LocalDateTime.of(2026, 12, 1, 10, 0, 0));

        // HTML 标签 / 属性词只在富文本 content 里，绝不能被命中
        assertThat(searchTotal(token, "span")).isZero();
        assertThat(searchTotal(token, "tag-box")).isZero();
        assertThat(searchTotal(token, "class")).isZero();
        assertThat(searchTotal(token, "<p>")).isZero();

        // 纯文本副本与标题可命中
        assertThat(searchIds(token, "丽江")).containsExactly(id);
        assertThat(searchIds(token, "漫步")).containsExactly(id);
        assertThat(searchIds(token, "丽江攻略")).containsExactly(id);
        // 前后空白 trim 后仍命中
        assertThat(searchIds(token, "  漫步  ")).containsExactly(id);

        // 空串 / 纯空格 = 不作为条件
        JsonNode blank = body(getWithToken(PAGE + "?keyword=" + encode("   "), token)).path("data");
        assertThat(blank.path("total").asLong()).isEqualTo(1);

        // LIKE 通配符按字面量匹配：% / _ 不得放大成全表命中
        assertThat(searchTotal(token, "%")).isZero();
        assertThat(searchTotal(token, "_")).isZero();

        // 无结果空页
        ResponseEntity<String> empty = getWithToken(PAGE + "?keyword=" + encode("不存在的词"), token);
        assertThat(empty.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(empty).path("data").path("records")).isEmpty();
        assertThat(body(empty).path("data").path("total").asLong()).isZero();
    }

    // ------------------------------------------------------------------
    // 3. 组合筛选、花费区间与非法参数
    // ------------------------------------------------------------------

    @Test
    void combinedFiltersCostRangeAndValidation() throws Exception {
        String token = registerAndLogin("author3", "123456");
        long uid = userIdOf("author3");
        long dst1 = insertDestination("雪山目的地");
        long dst2 = insertDestination("海边目的地");
        long deletedDst = insertDestination("已删目的地", 0, 1);
        long tagA = insertTag("徒步");
        long tagB = insertTag("美食");
        long deletedTag = insertTag("已删标签", 1);

        long a1 = insertArticle(uid, dst1, "雪山A", "<p>雪山徒步正文</p>", "雪山徒步正文", 3, 1000,
                0, 0, 0, 0, 2, 0, LocalDateTime.of(2026, 12, 1, 10, 0, 0));
        long a2 = insertArticle(uid, dst1, "雪山B", "<p>雪山徒步正文</p>", "雪山徒步正文", 4, 3000,
                0, 0, 0, 0, 2, 0, LocalDateTime.of(2026, 12, 2, 10, 0, 0));
        long a3 = insertArticle(uid, dst1, "雪山美食", "<p>雪山美食正文</p>", "雪山美食正文", 2, 500,
                0, 0, 0, 0, 2, 0, LocalDateTime.of(2026, 12, 3, 10, 0, 0));
        insertArticle(uid, dst2, "雪山C", "<p>雪山正文</p>", "雪山正文", 3, 2000, 0, 0, 0, 0, 2, 0,
                LocalDateTime.of(2026, 12, 4, 10, 0, 0));
        long a5 = insertArticle(uid, dst1, "海边D", "<p>海边正文</p>", "海边正文", 3, 1000, 0, 0, 0, 0, 2, 0,
                LocalDateTime.of(2026, 12, 5, 10, 0, 0));
        long deletedDstArticle = insertArticle(uid, deletedDst, "已删目的地攻略", "正文", 2, 0);
        linkTag(a1, tagA);
        linkTag(a2, tagA);
        linkTag(a3, tagB);
        linkTag(a5, tagA);

        // 目的地 + 标签 + 关键词 组合：同时满足全部条件
        assertThat(queryIds("?destinationId=" + dst1 + "&tagId=" + tagA + "&keyword=" + encode("雪山")))
                .containsExactly(a2, a1); // 默认最新：create_time DESC

        // 再叠加花费区间
        assertThat(queryIds("?destinationId=" + dst1 + "&tagId=" + tagA + "&keyword=" + encode("雪山")
                + "&minCost=1500")).containsExactly(a2);
        assertThat(queryIds("?destinationId=" + dst1 + "&tagId=" + tagA + "&keyword=" + encode("雪山")
                + "&maxCost=1500")).containsExactly(a1);
        assertThat(queryIds("?destinationId=" + dst1 + "&minCost=1000&maxCost=1000")).containsExactly(a5, a1);

        // 仅标签
        assertThat(queryIds("?tagId=" + tagB)).containsExactly(a3);
        // keyword 不匹配
        assertThat(queryIds("?destinationId=" + dst1 + "&keyword=" + encode("不匹配"))).isEmpty();

        // 标签已逻辑删 / 不存在 → 空页（200）
        ResponseEntity<String> deletedTagResp = getWithToken(PAGE + "?tagId=" + deletedTag, token);
        assertThat(deletedTagResp.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(deletedTagResp).path("data").path("total").asLong()).isZero();
        ResponseEntity<String> missingTagResp = getWithToken(PAGE + "?tagId=999999", token);
        assertThat(missingTagResp.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(missingTagResp).path("data").path("total").asLong()).isZero();

        // 目的地已逻辑删 → 列表筛选不返回其攻略
        ResponseEntity<String> deletedDstResp = getWithToken(PAGE + "?destinationId=" + deletedDst, token);
        assertThat(deletedDstResp.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(deletedDstResp).path("data").path("total").asLong()).isZero();
        assertThat(deletedDstArticle).isPositive();

        // 花费区间非法（min > max）→ 400
        assertErrorEnvelope(getWithToken(PAGE + "?minCost=2000&maxCost=1000", token), 400);

        // 非法排序参数 → 400（大小写敏感，仅 latest / hot）
        assertErrorEnvelope(getWithToken(PAGE + "?sort=hotest", token), 400);
        assertErrorEnvelope(getWithToken(PAGE + "?sort=HOT", token), 400);
        assertErrorEnvelope(getWithToken(PAGE + "?sort=create_time", token), 400);

        // 显式 sort=latest / sort=hot 均合法
        assertThat(getWithToken(PAGE + "?sort=latest", token).getStatusCodeValue()).isEqualTo(200);
        assertThat(getWithToken(PAGE + "?sort=hot", token).getStatusCodeValue()).isEqualTo(200);
    }

    // ------------------------------------------------------------------
    // 4. 分页边界
    // ------------------------------------------------------------------

    @Test
    void pageSizeCappedAtFiftyAndPaginationStable() throws Exception {
        String token = registerAndLogin("author4", "123456");
        long uid = userIdOf("author4");
        long dst = insertDestination("分页目的地");
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 55; i++) {
            ids.add(insertArticle(uid, dst, "分页攻略" + i, "正文" + i, 2, 0));
        }

        // pageSize=100 截断为上限 50
        ResponseEntity<String> capped = getWithToken(PAGE + "?pageSize=100", token);
        assertThat(capped.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(capped).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(55);
        assertThat(data.path("records")).hasSize(50);
        assertThat(data.path("pages").asLong()).isEqualTo(2);

        // 第二页承接剩余 5 条，两页无重复无遗漏
        JsonNode page2 = body(getWithToken(PAGE + "?pageNum=2&pageSize=50", token)).path("data");
        assertThat(page2.path("records")).hasSize(5);
        List<Long> seen = new ArrayList<>();
        for (JsonNode n : data.path("records")) {
            seen.add(n.path("id").asLong());
        }
        for (JsonNode n : page2.path("records")) {
            seen.add(n.path("id").asLong());
        }
        assertThat(seen).hasSize(55).doesNotHaveDuplicates();

        // 默认 pageSize=10
        JsonNode defaults = body(getWithToken(PAGE, token)).path("data");
        assertThat(defaults.path("records")).hasSize(10);
        assertThat(defaults.path("pages").asLong()).isEqualTo(6);
    }

    // ------------------------------------------------------------------
    // 5. 排序与破缺（GDD §0.5）
    // ------------------------------------------------------------------

    @Test
    void latestSortUsesCreateTimeThenIdDesc() throws Exception {
        String token = registerAndLogin("author5", "123456");
        long uid = userIdOf("author5");
        long dst = insertDestination("最新排序目的地");
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 10, 12, 0, 0);

        long older = insertApprovedAt(uid, dst, "较早", t0.minusDays(1), 0, 0, 0);
        long id1 = insertApprovedAt(uid, dst, "同刻1", t0, 0, 0, 0);
        long id2 = insertApprovedAt(uid, dst, "同刻2", t0, 0, 0, 0);
        long id3 = insertApprovedAt(uid, dst, "同刻3", t0, 0, 0, 0);

        // create_time DESC，同值按 id DESC 破缺
        assertThat(queryIds("?sort=latest")).containsExactly(id3, id2, id1, older);
        // 缺省即最新
        assertThat(queryIds("")).containsExactly(id3, id2, id1, older);
    }

    @Test
    void hotSortUsesLikePlusCollectThenViewThenIdDesc() throws Exception {
        String token = registerAndLogin("author6", "123456");
        long uid = userIdOf("author6");
        long dst = insertDestination("最热排序目的地");
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 10, 12, 0, 0);

        // like + collect 之和为主热度，view_count 为第二破缺，id DESC 为最终破缺
        long h1 = insertApprovedAt(uid, dst, "热度10浏览100", t0, 5, 5, 100);
        long h2 = insertApprovedAt(uid, dst, "热度10浏览200先", t0, 5, 5, 200);
        long h3 = insertApprovedAt(uid, dst, "热度11浏览1", t0, 6, 5, 1);
        long h4 = insertApprovedAt(uid, dst, "热度10浏览200后", t0.minusDays(1), 5, 5, 200);

        // h3 (11) → h4 (10, 200, id 最大) → h2 (10, 200) → h1 (10, 100)
        assertThat(queryIds("?sort=hot")).containsExactly(h3, h4, h2, h1);
    }

    // ------------------------------------------------------------------
    // 6. 详情：浏览量原子自增
    // ------------------------------------------------------------------

    @Test
    void detailIncrementsViewCountForApprovedAndKeepsUpdateTime() throws Exception {
        String authorToken = registerAndLogin("author7", "123456");
        long authorId = userIdOf("author7");
        String readerToken = registerAndLogin("reader7", "123456");
        long dst = insertDestination("浏览量目的地");
        LocalDateTime fixed = LocalDateTime.of(2026, 12, 1, 10, 0, 0);
        long id = insertArticle(authorId, dst, "浏览量攻略", "<p>正文</p>", "正文", 3, 1000,
                10, 0, 0, 0, 2, 0, fixed);

        // 游客访问：viewCount 每次 +1，且返回库内最新值
        JsonNode first = body(getWithToken("/api/article/" + id, null)).path("data");
        assertThat(first.path("viewCount").asInt()).isEqualTo(11);
        JsonNode second = body(getWithToken("/api/article/" + id, null)).path("data");
        assertThat(second.path("viewCount").asInt()).isEqualTo(12);

        // 登录用户访问同样 +1
        JsonNode third = body(getWithToken("/api/article/" + id, readerToken)).path("data");
        assertThat(third.path("viewCount").asInt()).isEqualTo(13);

        // 作者访问自己的通过态攻略按公开读路径处理（+1）
        JsonNode fourth = body(getWithToken("/api/article/" + id, authorToken)).path("data");
        assertThat(fourth.path("viewCount").asInt()).isEqualTo(14);

        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, id))
                .isEqualTo(14);
        // 浏览行为不应扰动 update_time（「我的发布」按 update_time 排序）
        assertThat(jdbc.queryForObject("SELECT update_time FROM article WHERE id = ?", Timestamp.class, id))
                .isEqualTo(Timestamp.valueOf(fixed));
    }

    // ------------------------------------------------------------------
    // 7. 详情：点赞 / 收藏互动态
    // ------------------------------------------------------------------

    @Test
    void detailLikedAndCollectedFlagsReflectLoginState() throws Exception {
        String authorToken = registerAndLogin("author8", "123456");
        long authorId = userIdOf("author8");
        String userToken = registerAndLogin("reader8", "123456");
        long userId = userIdOf("reader8");
        String otherToken = registerAndLogin("reader8b", "123456");
        long dst = insertDestination("互动态目的地");
        long id = insertArticle(authorId, dst, "互动态攻略", "正文", 2, 0);
        insertLikeRecord(userId, id);
        insertCollectRecord(userId, id);

        JsonNode loggedIn = body(getWithToken("/api/article/" + id, userToken)).path("data");
        assertThat(loggedIn.path("liked").asBoolean()).isTrue();
        assertThat(loggedIn.path("collected").asBoolean()).isTrue();

        // 游客恒为 false
        JsonNode guest = body(getWithToken("/api/article/" + id, null)).path("data");
        assertThat(guest.path("liked").asBoolean()).isFalse();
        assertThat(guest.path("collected").asBoolean()).isFalse();

        // 未点赞未收藏的其他登录用户为 false
        JsonNode other = body(getWithToken("/api/article/" + id, otherToken)).path("data");
        assertThat(other.path("liked").asBoolean()).isFalse();
        assertThat(other.path("collected").asBoolean()).isFalse();

        // 作者本人未点赞未收藏
        JsonNode author = body(getWithToken("/api/article/" + id, authorToken)).path("data");
        assertThat(author.path("liked").asBoolean()).isFalse();
        assertThat(author.path("collected").asBoolean()).isFalse();
    }

    // ------------------------------------------------------------------
    // 8. 详情：五态可见性、作者预览与 404
    // ------------------------------------------------------------------

    @Test
    void detailVisibilityMatrixForNonApprovedAndDeleted() throws Exception {
        String authorToken = registerAndLogin("author9", "123456");
        long authorId = userIdOf("author9");
        String otherToken = registerAndLogin("other9", "123456");
        long dst = insertDestination("可见性目的地");
        LocalDateTime fixed = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

        long draft = insertArticle(authorId, dst, "草稿", "<p>草稿</p>", "草稿", 3, 1000,
                7, 0, 0, 0, 0, 0, fixed);
        long pending = insertArticle(authorId, dst, "待审", "<p>待审</p>", "待审", 3, 1000,
                7, 0, 0, 0, 1, 0, fixed);
        long rejected = insertArticle(authorId, dst, "驳回", "<p>驳回</p>", "驳回", 3, 1000,
                7, 0, 0, 0, 3, 0, fixed);
        long offShelf = insertArticle(authorId, dst, "下架", "<p>下架</p>", "下架", 3, 1000,
                7, 0, 0, 0, 4, 0, fixed);
        long deletedApproved = insertArticle(authorId, dst, "已删通过", "<p>已删</p>", "已删", 3, 1000,
                7, 0, 0, 0, 2, 1, fixed);
        jdbc.update("UPDATE article SET reject_reason = ? WHERE id = ?", "正文含违禁内容", rejected);
        jdbc.update("UPDATE article SET reject_reason = ? WHERE id = ?", "存在违规导流", offShelf);

        long[] nonApproved = {draft, pending, rejected, offShelf};
        int[] expectedStatus = {0, 1, 3, 4};
        for (int i = 0; i < nonApproved.length; i++) {
            long id = nonApproved[i];
            // 游客与其他登录用户：非通过态一律 404「内容不存在或不可见」
            assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);
            assertErrorEnvelope(getWithToken("/api/article/" + id, otherToken), 404);

            // 作者本人：预览视图 200，返回真实状态，浏览量不增加
            ResponseEntity<String> previewResp = getWithToken("/api/article/" + id, authorToken);
            assertThat(previewResp.getStatusCodeValue()).isEqualTo(200);
            JsonNode preview = body(previewResp).path("data");
            assertThat(preview.path("status").asInt()).isEqualTo(expectedStatus[i]);
            assertThat(preview.path("viewCount").asInt()).isEqualTo(7);
            if (expectedStatus[i] == 3) {
                assertThat(preview.path("rejectReason").asText()).isEqualTo("正文含违禁内容");
            }
            if (expectedStatus[i] == 4) {
                assertThat(preview.path("rejectReason").asText()).isEqualTo("存在违规导流");
            }
            assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, id))
                    .isEqualTo(7);
        }

        // 已逻辑删除的通过态攻略：作者也不可见，一律 404
        assertErrorEnvelope(getWithToken("/api/article/" + deletedApproved, null), 404);
        assertErrorEnvelope(getWithToken("/api/article/" + deletedApproved, authorToken), 404);
        // 不存在 → 404
        assertErrorEnvelope(getWithToken("/api/article/999999", null), 404);
        assertErrorEnvelope(getWithToken("/api/article/999999", authorToken), 404);
    }

    // ------------------------------------------------------------------
    // 9. 详情装配：作者 / 目的地 / 标签（已删标签不展示）
    // ------------------------------------------------------------------

    @Test
    void detailAssemblesAuthorDestinationAndActiveTagsWithoutSensitiveFields() throws Exception {
        String token = registerAndLogin("xiaohai", "123456");
        long authorId = userIdOf("xiaohai");
        jdbc.update("UPDATE user SET nickname = ?, avatar = ? WHERE id = ?", "小海", "/uploads/202612/avatar.jpg",
                authorId);
        long dst = insertDestination("青岛");
        long tag1 = insertTag("美食");
        long tag2 = insertTag("海景");
        long deletedTag = insertTag("已逻辑删标签", 1);
        long id = insertArticle(authorId, dst, "青岛老城区漫步",
                "<p>青岛<strong>老城区</strong>漫步</p>", "青岛老城区漫步", 3, 2000,
                5, 2, 1, 4, 2, 0, LocalDateTime.of(2026, 10, 28, 9, 0, 0));
        linkTag(id, tag1);
        linkTag(id, tag2);
        linkTag(id, deletedTag);

        ResponseEntity<String> resp = getWithToken("/api/article/" + id, token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(resp).path("data");

        assertThat(data.path("id").asLong()).isEqualTo(id);
        assertThat(data.path("title").asText()).isEqualTo("青岛老城区漫步");
        assertThat(data.path("content").asText()).isEqualTo("<p>青岛<strong>老城区</strong>漫步</p>");
        assertThat(data.path("coverImg").asText()).isEqualTo(DEFAULT_COVER);
        assertThat(data.path("destinationId").asLong()).isEqualTo(dst);
        assertThat(data.path("destinationName").asText()).isEqualTo("青岛");
        assertThat(data.path("authorId").asLong()).isEqualTo(authorId);
        assertThat(data.path("authorNickname").asText()).isEqualTo("小海");
        assertThat(data.path("authorAvatar").asText()).isEqualTo("/uploads/202612/avatar.jpg");
        assertThat(data.path("days").asInt()).isEqualTo(3);
        assertThat(data.path("cost").asInt()).isEqualTo(2000);
        assertThat(data.path("viewCount").asInt()).isEqualTo(6);
        assertThat(data.path("likeCount").asInt()).isEqualTo(2);
        assertThat(data.path("collectCount").asInt()).isEqualTo(1);
        assertThat(data.path("commentCount").asInt()).isEqualTo(4);
        assertThat(data.path("status").asInt()).isEqualTo(2);
        assertThat(data.path("createTime").asText()).isEqualTo("2026-10-28 09:00:00");

        // 标签：只展示未逻辑删除的两个，顺序按 tag id ASC
        JsonNode tags = data.path("tags");
        assertThat(tags).hasSize(2);
        assertThat(tags.get(0).path("id").asLong()).isEqualTo(tag1);
        assertThat(tags.get(0).path("name").asText()).isEqualTo("美食");
        assertThat(tags.get(1).path("id").asLong()).isEqualTo(tag2);
        assertThat(tags.get(1).path("name").asText()).isEqualTo("海景");

        // 绝不泄露账号敏感字段
        assertThat(data.path("password").isMissingNode()).isTrue();
        assertThat(data.path("username").isMissingNode()).isTrue();
        assertThat(resp.getBody()).doesNotContain("password");
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private long insertApprovedAt(long userId, long dst, String title, LocalDateTime createTime, int likeCount,
            int collectCount, int viewCount) {
        return insertArticle(userId, dst, title, "<p>" + title + "</p>", title, 3, 1000,
                viewCount, likeCount, collectCount, 0, 2, 0, createTime);
    }

    private List<Long> queryIds(String query) throws Exception {
        ResponseEntity<String> resp = getWithToken(PAGE + query, null);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : body(resp).path("data").path("records")) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }

    private List<Long> searchIds(String token, String keyword) throws Exception {
        ResponseEntity<String> resp = getWithToken(PAGE + "?keyword=" + encode(keyword), token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : body(resp).path("data").path("records")) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }

    private long searchTotal(String token, String keyword) throws Exception {
        ResponseEntity<String> resp = getWithToken(PAGE + "?keyword=" + encode(keyword), token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        return body(resp).path("data").path("total").asLong();
    }

    /** 直接返回原始关键词：TestRestTemplate 会对 String URL 做一次 UTF-8 百分号编码，预编码会导致双重编码。 */
    private static String encode(String value) {
        return value;
    }
}