package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 个人中心四列表集成测试（FR-USER-04 / FR-USER-05；GDD §0.5 / §0.6；方案 §8.3）。
 *
 * <p>覆盖：游客 401 与用户间数据隔离（含客户端 userId 参数被忽略）、我的发布五态全量 / status 筛选 /
 * 非法 status 400 / update_time DESC + id DESC 破缺 / pageSize 上限 50 / 标签排除已逻辑删除标签 /
 * 浏览行为不扰动排序；我的点赞与收藏按记录时间倒序 + 记录 id 倒序、取消后消失、
 * 下架 / 删除后从列表消失且 total 精确、记录行留库；我的评论倒序、本人删除与管理员强制删除后消失、
 * 所属攻略下架 / 恢复 / 删除后的可见性联动。
 */
class UserCenterApiTest extends ReadApiTestSupport {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

    private static final Set<String> ARTICLE_FIELDS = new HashSet<>(Arrays.asList(
            "id", "title", "coverImg", "status", "rejectReason", "updateTime",
            "viewCount", "likeCount", "collectCount", "commentCount",
            "destinationId", "destinationName", "tags"));

    private static final Set<String> RECORD_FIELDS = new HashSet<>(Arrays.asList(
            "articleId", "title", "coverImg", "authorNickname", "recordTime"));

    private static final Set<String> COMMENT_FIELDS = new HashSet<>(Arrays.asList(
            "commentId", "articleId", "articleTitle", "articleCoverImg", "content", "commentTime"));

    private static final String[] LIST_PATHS = {
            "/api/user/article/page", "/api/user/like/page",
            "/api/user/collect/page", "/api/user/comment/page"
    };

    // ------------------------------------------------------------------
    // 1. 权限边界与用户隔离
    // ------------------------------------------------------------------

    @Test
    void guestRejectedAndUsersIsolated() throws Exception {
        // 游客调用 4 个列表全部 401
        for (String path : LIST_PATHS) {
            assertErrorEnvelope(getWithToken(path, null), 401);
        }

        String tokenA = registerAndLogin("uc_usera", "123456");
        String tokenB = registerAndLogin("uc_userb", "123456");
        long uidA = userIdOf("uc_usera");
        long uidB = userIdOf("uc_userb");
        long dst = insertDestination("隔离目的地");

        // A 的通过态攻略；B 的通过态攻略
        long aArticle = insertArticle(uidA, dst, "A的攻略", "A正文", 2, 0);
        long bArticle = insertArticle(uidB, dst, "B的攻略", "B正文", 2, 0);

        // A 点赞 / 收藏 / 评论 B 的攻略；B 点赞 / 收藏 / 评论 A 的攻略
        assertThat(postJson("/api/like/" + bArticle, "", tokenA).getStatusCodeValue()).isEqualTo(200);
        assertThat(postJson("/api/collect/" + bArticle, "", tokenA).getStatusCodeValue()).isEqualTo(200);
        ResponseEntity<String> aComment = postJson("/api/comment",
                commentJson(bArticle, "A在B的攻略下评论"), tokenA);
        assertThat(aComment.getStatusCodeValue()).isEqualTo(200);

        assertThat(postJson("/api/like/" + aArticle, "", tokenB).getStatusCodeValue()).isEqualTo(200);
        assertThat(postJson("/api/collect/" + aArticle, "", tokenB).getStatusCodeValue()).isEqualTo(200);
        assertThat(postJson("/api/comment", commentJson(aArticle, "B在A的攻略下评论"), tokenB)
                .getStatusCodeValue()).isEqualTo(200);

        // A：四个列表只含自己的数据
        JsonNode aArticles = okData("/api/user/article/page", tokenA);
        assertThat(aArticles.path("total").asLong()).isEqualTo(1);
        assertThat(aArticles.path("records").get(0).path("id").asLong()).isEqualTo(aArticle);

        JsonNode aLikes = okData("/api/user/like/page", tokenA);
        assertThat(aLikes.path("total").asLong()).isEqualTo(1);
        assertThat(aLikes.path("records").get(0).path("articleId").asLong()).isEqualTo(bArticle);

        JsonNode aCollects = okData("/api/user/collect/page", tokenA);
        assertThat(aCollects.path("total").asLong()).isEqualTo(1);
        assertThat(aCollects.path("records").get(0).path("articleId").asLong()).isEqualTo(bArticle);

        JsonNode aComments = okData("/api/user/comment/page", tokenA);
        assertThat(aComments.path("total").asLong()).isEqualTo(1);
        assertThat(aComments.path("records").get(0).path("content").asText()).isEqualTo("A在B的攻略下评论");
        assertThat(aComments.path("records").get(0).path("articleTitle").asText()).isEqualTo("B的攻略");

        // 伪造客户端 userId 参数无效：仍只返回 A 自己的数据
        JsonNode forged = okData("/api/user/article/page?userId=" + uidB, tokenA);
        assertThat(forged.path("total").asLong()).isEqualTo(1);
        assertThat(forged.path("records").get(0).path("id").asLong()).isEqualTo(aArticle);
        JsonNode forgedLikes = okData("/api/user/like/page?userId=" + uidB, tokenA);
        assertThat(forgedLikes.path("total").asLong()).isEqualTo(1);
        assertThat(forgedLikes.path("records").get(0).path("articleId").asLong()).isEqualTo(bArticle);

        // B：四个列表只含 B 自己的数据
        JsonNode bArticles = okData("/api/user/article/page", tokenB);
        assertThat(bArticles.path("total").asLong()).isEqualTo(1);
        assertThat(bArticles.path("records").get(0).path("id").asLong()).isEqualTo(bArticle);
        assertThat(okData("/api/user/like/page", tokenB).path("records").get(0).path("articleId").asLong())
                .isEqualTo(aArticle);
        assertThat(okData("/api/user/collect/page", tokenB).path("records").get(0).path("articleId").asLong())
                .isEqualTo(aArticle);
        JsonNode bComments = okData("/api/user/comment/page", tokenB);
        assertThat(bComments.path("total").asLong()).isEqualTo(1);
        assertThat(bComments.path("records").get(0).path("content").asText()).isEqualTo("B在A的攻略下评论");

        // 登录档 ADMIN 亦可访问（不限于 USER）
        assertThat(getWithToken("/api/user/article/page", adminToken()).getStatusCodeValue()).isEqualTo(200);

        // 既有 M1 /api/user/profile 不受影响
        ResponseEntity<String> profile = getWithToken("/api/user/profile", tokenA);
        assertThat(profile.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(profile).path("data").path("username").asText()).isEqualTo("uc_usera");
    }

    // ------------------------------------------------------------------
    // 2. 我的发布：五态全量 / status 筛选 / 非法 400 / 排序破缺 / 分页上限 / 标签口径
    // ------------------------------------------------------------------

    @Test
    void myArticlesFiveStatesFilterSortingAndTagRule() throws Exception {
        String tokenA = registerAndLogin("uc_author", "123456");
        long uidA = userIdOf("uc_author");
        String tokenB = registerAndLogin("uc_other", "123456");
        long uidB = userIdOf("uc_other");
        long dst = insertDestination("三亚");

        long tagActive1 = insertTag("海岛");
        long tagActive2 = insertTag("美食");
        long tagDeleted = insertTag("旧标签", 1);

        // 五态各一篇 + 已逻辑删除一篇（时间递增，用于验证 update_time DESC）
        long draftId = insertArticle(uidA, null, "草稿攻略", "<p>草稿</p>", "草稿", 3, 1000,
                0, 0, 0, 0, 0, 0, BASE);
        // 显式回写 update_time，避免 ON UPDATE CURRENT_TIMESTAMP 把草稿时间刷新为当前时刻
        jdbc.update("UPDATE article SET cover_img = NULL, update_time = ? WHERE id = ?",
                Timestamp.valueOf(BASE), draftId);
        long pendingId = insertArticle(uidA, dst, "待审攻略", "<p>待审</p>", "待审", 3, 1000,
                0, 0, 0, 0, 1, 0, BASE.plusHours(1));
        long approvedId = insertArticle(uidA, dst, "通过攻略", "<p>通过</p>", "通过", 3, 1000,
                0, 0, 0, 0, 2, 0, BASE.plusHours(2));
        long rejectedId = insertArticle(uidA, dst, "驳回攻略", "<p>驳回</p>", "驳回", 3, 1000,
                10, 5, 3, 2, 3, 0, BASE.plusHours(3));
        setRejectReason(rejectedId, "正文含违禁内容", BASE.plusHours(3));
        long offShelfId = insertArticle(uidA, dst, "下架攻略", "<p>下架</p>", "下架", 3, 1000,
                0, 0, 0, 0, 4, 0, BASE.plusHours(4));
        setRejectReason(offShelfId, "图片违规", BASE.plusHours(4));
        long deletedId = insertArticle(uidA, dst, "已删攻略", "<p>已删</p>", "已删", 3, 1000,
                0, 0, 0, 0, 2, 1, BASE.plusHours(5));

        // 标签关联：通过攻略挂 2 个有效标签 + 1 个已逻辑删除标签；驳回攻略挂 1 个有效标签
        linkTag(approvedId, tagActive1);
        linkTag(approvedId, tagActive2);
        linkTag(approvedId, tagDeleted);
        linkTag(rejectedId, tagActive1);

        // B 的攻略时间更晚，不应出现在 A 的列表
        insertArticle(uidB, dst, "B的攻略", "<p>B</p>", "B", 3, 1000, 0, 0, 0, 0, 2, 0, BASE.plusDays(1));

        // 不传 status：五种状态全量，排除已逻辑删除；update_time DESC（并列 id DESC）
        ResponseEntity<String> resp = getWithToken("/api/user/article/page", tokenA);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        assertThat(resp.getBody()).doesNotContain("password");
        JsonNode data = body(resp).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(5);
        assertThat(data.path("pages").asLong()).isEqualTo(1);
        JsonNode records = data.path("records");
        assertThat(records.size()).isEqualTo(5);
        List<Long> orderedIds = new ArrayList<>();
        for (JsonNode row : records) {
            orderedIds.add(row.path("id").asLong());
            assertFieldSet(row, ARTICLE_FIELDS);
        }
        assertThat(orderedIds).containsExactly(offShelfId, rejectedId, approvedId, pendingId, draftId);
        assertThat(orderedIds).doesNotContain(deletedId);

        // 驳回态：理由留痕 + 四计数 + 目的地 + 有效标签
        JsonNode rejected = okData("/api/user/article/page?status=3", tokenA);
        assertThat(rejected.path("total").asLong()).isEqualTo(1);
        JsonNode r = rejected.path("records").get(0);
        assertThat(r.path("id").asLong()).isEqualTo(rejectedId);
        assertThat(r.path("status").asInt()).isEqualTo(3);
        assertThat(r.path("rejectReason").asText()).isEqualTo("正文含违禁内容");
        assertThat(r.path("viewCount").asInt()).isEqualTo(10);
        assertThat(r.path("likeCount").asInt()).isEqualTo(5);
        assertThat(r.path("collectCount").asInt()).isEqualTo(3);
        assertThat(r.path("commentCount").asInt()).isEqualTo(2);
        assertThat(r.path("updateTime").asText()).isEqualTo("2026-12-01 13:00:00");
        assertThat(r.path("destinationId").asLong()).isEqualTo(dst);
        assertThat(r.path("destinationName").asText()).isEqualTo("三亚");
        assertThat(tagNames(r)).containsExactly("海岛");

        // 下架态：理由留痕
        JsonNode offShelf = okData("/api/user/article/page?status=4", tokenA);
        assertThat(offShelf.path("total").asLong()).isEqualTo(1);
        assertThat(offShelf.path("records").get(0).path("rejectReason").asText()).isEqualTo("图片违规");

        // 通过态：标签只装配未逻辑删除的标签（GDD FR-ADMIN-TAG-01 / HLD §3.2 剪裁 3）
        JsonNode approved = okData("/api/user/article/page?status=2", tokenA);
        assertThat(approved.path("total").asLong()).isEqualTo(1);
        assertThat(approved.path("records").get(0).path("id").asLong()).isEqualTo(approvedId);
        assertThat(tagNames(approved.path("records").get(0))).containsExactly("海岛", "美食");
        assertThat(approved.path("records").get(0).path("rejectReason").isNull()).isTrue();

        // 草稿态：封面缺失 coverImg = null；目的地为空
        JsonNode draft = okData("/api/user/article/page?status=0", tokenA);
        assertThat(draft.path("total").asLong()).isEqualTo(1);
        assertThat(draft.path("records").get(0).path("coverImg").isNull()).isTrue();
        assertThat(draft.path("records").get(0).path("destinationId").isNull()).isTrue();
        assertThat(draft.path("records").get(0).path("destinationName").isNull()).isTrue();

        // 非法 status → 400（越界 / 负数 / 非数字）
        assertErrorEnvelope(getWithToken("/api/user/article/page?status=99", tokenA), 400);
        assertErrorEnvelope(getWithToken("/api/user/article/page?status=-1", tokenA), 400);
        assertErrorEnvelope(getWithToken("/api/user/article/page?status=abc", tokenA), 400);

        // 浏览行为不扰动排序：作者预览通过态详情使 view_count +1，update_time 不变
        assertThat(getWithToken("/api/article/" + approvedId, tokenA).getStatusCodeValue()).isEqualTo(200);
        JsonNode afterView = okData("/api/user/article/page", tokenA);
        List<Long> orderAfterView = new ArrayList<>();
        for (JsonNode row : afterView.path("records")) {
            orderAfterView.add(row.path("id").asLong());
            if (row.path("id").asLong() == approvedId) {
                assertThat(row.path("viewCount").asInt()).isEqualTo(1);
                assertThat(row.path("updateTime").asText()).isEqualTo("2026-12-01 12:00:00");
            }
        }
        assertThat(orderAfterView).containsExactly(offShelfId, rejectedId, approvedId, pendingId, draftId);

        // 排序破缺：update_time 相同按 id DESC
        long tieOld = insertArticle(uidA, null, "同刻旧", "<p>a</p>", "a", 3, 1000, 0, 0, 0, 0, 0, 0,
                BASE.plusHours(10));
        long tieNew = insertArticle(uidA, null, "同刻新", "<p>b</p>", "b", 3, 1000, 0, 0, 0, 0, 0, 0,
                BASE.plusHours(10));
        JsonNode tied = okData("/api/user/article/page?pageSize=50", tokenA);
        assertThat(tied.path("total").asLong()).isEqualTo(7);
        assertThat(tied.path("records").get(0).path("id").asLong()).isEqualTo(tieNew);
        assertThat(tied.path("records").get(1).path("id").asLong()).isEqualTo(tieOld);

        // 分页上限：默认 pageSize=10；pageSize=100 截断至 50
        String tokenP = registerAndLogin("uc_page", "123456");
        long uidP = userIdOf("uc_page");
        for (int i = 0; i < 55; i++) {
            insertArticle(uidP, null, "分页攻略" + i, "<p>正文" + i + "</p>", "正文" + i, 3, 1000,
                    0, 0, 0, 0, 0, 0, BASE.plusMinutes(i));
        }
        JsonNode defaultPage = okData("/api/user/article/page", tokenP);
        assertThat(defaultPage.path("total").asLong()).isEqualTo(55);
        assertThat(defaultPage.path("records").size()).isEqualTo(10);
        assertThat(defaultPage.path("pages").asLong()).isEqualTo(6);

        JsonNode capped = okData("/api/user/article/page?pageSize=100", tokenP);
        assertThat(capped.path("total").asLong()).isEqualTo(55);
        assertThat(capped.path("records").size()).isEqualTo(50);
        assertThat(capped.path("pages").asLong()).isEqualTo(2);
    }

    // ------------------------------------------------------------------
    // 3. 我的点赞与收藏：闭环 + 排序破缺 + 取消 / 下架 / 删除联动
    // ------------------------------------------------------------------

    @Test
    void likesAndCollectsLifecycleWithOffShelfAndDelete() throws Exception {
        String tokenA = registerAndLogin("uc_reader", "123456");
        String tokenB = registerAndLogin("authorb", "123456");
        long uidB = userIdOf("authorb");
        String admin = adminToken();
        long dst = insertDestination("青岛");

        long a1 = insertArticle(uidB, dst, "青岛老城区漫步", "正文1", 2, 0);
        long a2 = insertArticle(uidB, dst, "栈桥看海", "正文2", 2, 0);
        long a3 = insertArticle(uidB, dst, "八大关秋色", "正文3", 2, 0);

        // 串联 T4：A 依次点赞三篇、收藏两篇
        for (long id : new long[] {a1, a2, a3}) {
            assertThat(postJson("/api/like/" + id, "", tokenA).getStatusCodeValue()).isEqualTo(200);
        }
        for (long id : new long[] {a1, a3}) {
            assertThat(postJson("/api/collect/" + id, "", tokenA).getStatusCodeValue()).isEqualTo(200);
        }

        // 置确定性的记录时间：a1 / a2 同刻（验证记录 id DESC 破缺），a3 更早
        setRecordTime("like_record", userIdOf("uc_reader"), a1, LocalDateTime.of(2026, 12, 2, 10, 0, 0));
        setRecordTime("like_record", userIdOf("uc_reader"), a2, LocalDateTime.of(2026, 12, 2, 10, 0, 0));
        setRecordTime("like_record", userIdOf("uc_reader"), a3, LocalDateTime.of(2026, 12, 1, 10, 0, 0));
        setRecordTime("collect_record", userIdOf("uc_reader"), a1, LocalDateTime.of(2026, 12, 1, 10, 0, 0));
        setRecordTime("collect_record", userIdOf("uc_reader"), a3, LocalDateTime.of(2026, 12, 4, 10, 0, 0));

        // 我的点赞：按记录 create_time DESC，并列记录 id DESC；字段 5 件
        ResponseEntity<String> likeResp = getWithToken("/api/user/like/page", tokenA);
        assertThat(likeResp.getStatusCodeValue()).isEqualTo(200);
        assertThat(likeResp.getBody()).doesNotContain("password");
        JsonNode likeData = body(likeResp).path("data");
        assertThat(likeData.path("total").asLong()).isEqualTo(3);
        JsonNode likeRecords = likeData.path("records");
        assertThat(likeIds(likeRecords)).containsExactly(a2, a1, a3);
        for (JsonNode row : likeRecords) {
            assertFieldSet(row, RECORD_FIELDS);
            assertThat(row.path("authorNickname").asText()).isEqualTo("authorb");
            assertThat(row.path("coverImg").asText()).isEqualTo(DEFAULT_COVER);
        }
        JsonNode firstLike = likeRecords.get(0);
        assertThat(firstLike.path("title").asText()).isEqualTo("栈桥看海");
        assertThat(firstLike.path("recordTime").asText()).isEqualTo("2026-12-02 10:00:00");
        assertThat(likeRecords.get(2).path("recordTime").asText()).isEqualTo("2026-12-01 10:00:00");

        // 我的收藏：仅两篇，按收藏记录时间倒序
        JsonNode collectData = okData("/api/user/collect/page", tokenA);
        assertThat(collectData.path("total").asLong()).isEqualTo(2);
        JsonNode collectRecords = collectData.path("records");
        assertThat(likeIds(collectRecords)).containsExactly(a3, a1);
        for (JsonNode row : collectRecords) {
            assertFieldSet(row, RECORD_FIELDS);
            assertThat(row.path("authorNickname").asText()).isEqualTo("authorb");
        }
        assertThat(collectRecords.get(0).path("recordTime").asText()).isEqualTo("2026-12-04 10:00:00");

        // 分页：pageSize=2 两页，total 为全量
        JsonNode page1 = okData("/api/user/like/page?pageNum=1&pageSize=2", tokenA);
        assertThat(page1.path("total").asLong()).isEqualTo(3);
        assertThat(page1.path("pages").asLong()).isEqualTo(2);
        assertThat(likeIds(page1.path("records"))).containsExactly(a2, a1);
        JsonNode page2 = okData("/api/user/like/page?pageNum=2&pageSize=2", tokenA);
        assertThat(likeIds(page2.path("records"))).containsExactly(a3);

        // 取消点赞 a2 → 立即消失；随后再次点赞生成新行，成为最近一次行为排到最前
        assertThat(delete("/api/like/" + a2, tokenA).getStatusCodeValue()).isEqualTo(200);
        assertThat(likeIds(okData("/api/user/like/page", tokenA).path("records")))
                .containsExactly(a1, a3);
        assertThat(postJson("/api/like/" + a2, "", tokenA).getStatusCodeValue()).isEqualTo(200);
        assertThat(likeIds(okData("/api/user/like/page", tokenA).path("records")))
                .containsExactly(a2, a1, a3);
        assertThat(delete("/api/like/" + a2, tokenA).getStatusCodeValue()).isEqualTo(200);
        assertThat(likeIds(okData("/api/user/like/page", tokenA).path("records")))
                .containsExactly(a1, a3);

        // 取消收藏 a3 → 立即消失
        assertThat(delete("/api/collect/" + a3, tokenA).getStatusCodeValue()).isEqualTo(200);
        assertThat(likeIds(okData("/api/user/collect/page", tokenA).path("records"))).containsExactly(a1);

        // 串联 T5：管理员下架 a1 → 点赞 / 收藏列表均在 SQL 层过滤，total 精确；记录行仍留库
        ResponseEntity<String> off = putJson("/api/admin/article/" + a1 + "/off-shelf",
                "{\"rejectReason\":\"内容违规\"}", admin);
        assertThat(off.getStatusCodeValue()).isEqualTo(200);

        JsonNode likesAfterOff = okData("/api/user/like/page", tokenA);
        assertThat(likesAfterOff.path("total").asLong()).isEqualTo(1);
        assertThat(likeIds(likesAfterOff.path("records"))).containsExactly(a3);
        JsonNode collectsAfterOff = okData("/api/user/collect/page", tokenA);
        assertThat(collectsAfterOff.path("total").asLong()).isZero();
        assertThat(collectsAfterOff.path("records").size()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM like_record WHERE article_id = ?",
                Integer.class, a1)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM collect_record WHERE article_id = ?",
                Integer.class, a1)).isEqualTo(1);

        // 串联 T2：作者删除 a3（原通过态可删）→ 点赞列表清空且 total=0，接口稳定 200
        assertThat(delete("/api/article/" + a3, tokenB).getStatusCodeValue()).isEqualTo(200);
        JsonNode likesAfterDelete = okData("/api/user/like/page", tokenA);
        assertThat(likesAfterDelete.path("total").asLong()).isZero();
        assertThat(likesAfterDelete.path("records").size()).isZero();

        // 恢复上架 a1 → 收藏记录重新可见（记录行未清理）
        assertThat(putJson("/api/admin/article/" + a1 + "/restore", "{}", admin).getStatusCodeValue())
                .isEqualTo(200);
        JsonNode collectsAfterRestore = okData("/api/user/collect/page", tokenA);
        assertThat(collectsAfterRestore.path("total").asLong()).isEqualTo(1);
        assertThat(likeIds(collectsAfterRestore.path("records"))).containsExactly(a1);
    }

    // ------------------------------------------------------------------
    // 4. 我的评论：闭环 + 本人删 / 管理员删 / 下架 / 删除联动
    // ------------------------------------------------------------------

    @Test
    void commentsLifecycleWithDeletionAndVisibility() throws Exception {
        String tokenA = registerAndLogin("uc_talker", "123456");
        long uidA = userIdOf("uc_talker");
        String tokenB = registerAndLogin("uc_writer", "123456");
        long uidB = userIdOf("uc_writer");
        String admin = adminToken();
        long dst = insertDestination("成都");

        long a1 = insertArticle(uidB, dst, "宽窄巷子一日", "正文1", 2, 0);
        long a2 = insertArticle(uidB, dst, "火锅地图", "正文2", 2, 0);

        // 串联 T4：A 发三条评论（a1 两条、a2 一条）；B 也发一条（不应进入 A 的列表）
        long c1 = postComment(tokenA, a1, "写得太详细了！");
        long c2 = postComment(tokenA, a2, "火锅收藏了");
        long c3 = postComment(tokenA, a1, "周末就去");
        long cB = postComment(tokenB, a1, "作者自评");

        // 置确定性的评论时间：c1 / c2 同刻（评论 id DESC 破缺），c3 更早
        setCommentTime(c1, LocalDateTime.of(2026, 12, 2, 10, 0, 0));
        setCommentTime(c2, LocalDateTime.of(2026, 12, 2, 10, 0, 0));
        setCommentTime(c3, LocalDateTime.of(2026, 12, 1, 10, 0, 0));

        ResponseEntity<String> resp = getWithToken("/api/user/comment/page", tokenA);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        assertThat(resp.getBody()).doesNotContain("password");
        JsonNode data = body(resp).path("data");
        assertThat(data.path("total").asLong()).isEqualTo(3);
        JsonNode records = data.path("records");
        assertThat(commentIds(records)).containsExactly(c2, c1, c3);
        assertThat(commentIds(records)).doesNotContain(cB);
        for (JsonNode row : records) {
            assertFieldSet(row, COMMENT_FIELDS);
            assertThat(row.path("articleCoverImg").asText()).isEqualTo(DEFAULT_COVER);
        }
        JsonNode first = records.get(0);
        assertThat(first.path("commentId").asLong()).isEqualTo(c2);
        assertThat(first.path("articleId").asLong()).isEqualTo(a2);
        assertThat(first.path("articleTitle").asText()).isEqualTo("火锅地图");
        assertThat(first.path("content").asText()).isEqualTo("火锅收藏了");
        assertThat(first.path("commentTime").asText()).isEqualTo("2026-12-02 10:00:00");
        assertThat(records.get(1).path("articleTitle").asText()).isEqualTo("宽窄巷子一日");
        assertThat(records.get(1).path("content").asText()).isEqualTo("写得太详细了！");
        assertThat(records.get(2).path("commentTime").asText()).isEqualTo("2026-12-01 10:00:00");

        // 分页：pageSize=2 两页
        JsonNode p1 = okData("/api/user/comment/page?pageNum=1&pageSize=2", tokenA);
        assertThat(p1.path("total").asLong()).isEqualTo(3);
        assertThat(p1.path("pages").asLong()).isEqualTo(2);
        assertThat(commentIds(p1.path("records"))).containsExactly(c2, c1);
        JsonNode p2 = okData("/api/user/comment/page?pageNum=2&pageSize=2", tokenA);
        assertThat(commentIds(p2.path("records"))).containsExactly(c3);

        // 本人删除（T4）→ 立即消失
        assertThat(delete("/api/comment/" + c3, tokenA).getStatusCodeValue()).isEqualTo(200);
        assertThat(commentIds(okData("/api/user/comment/page", tokenA).path("records")))
                .containsExactly(c2, c1);

        // 管理员强制删除（T5）→ 立即消失
        assertThat(delete("/api/admin/comment/" + c2, admin).getStatusCodeValue()).isEqualTo(200);
        assertThat(commentIds(okData("/api/user/comment/page", tokenA).path("records")))
                .containsExactly(c1);

        // 所属攻略下架（T5）→ 评论从列表消失、total 精确；评论行本身未删
        assertThat(putJson("/api/admin/article/" + a1 + "/off-shelf",
                "{\"rejectReason\":\"内容违规\"}", admin).getStatusCodeValue()).isEqualTo(200);
        JsonNode afterOff = okData("/api/user/comment/page", tokenA);
        assertThat(afterOff.path("total").asLong()).isZero();
        assertThat(afterOff.path("records").size()).isZero();
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, c1))
                .isZero();

        // 恢复上架 → 评论重新可见
        assertThat(putJson("/api/admin/article/" + a1 + "/restore", "{}", admin).getStatusCodeValue())
                .isEqualTo(200);
        assertThat(commentIds(okData("/api/user/comment/page", tokenA).path("records")))
                .containsExactly(c1);

        // 作者逻辑删除攻略（T2）→ 评论从列表消失，接口稳定 200 无异常
        assertThat(delete("/api/article/" + a1, tokenB).getStatusCodeValue()).isEqualTo(200);
        JsonNode afterDelete = okData("/api/user/comment/page", tokenA);
        assertThat(afterDelete.path("total").asLong()).isZero();
        assertThat(afterDelete.path("records").size()).isZero();

        // 直接造一条挂在已删除攻略下的未删评论，确认同样被过滤且不抛异常
        long cGhost = insertKey("INSERT INTO comment (article_id, user_id, content) VALUES (?, ?, ?)",
                a1, uidA, "已删攻略下的评论");
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, cGhost))
                .isZero();
        assertThat(okData("/api/user/comment/page", tokenA).path("total").asLong()).isZero();
        assertThat(uidB).isNotEqualTo(uidA);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private JsonNode okData(String path, String token) throws Exception {
        ResponseEntity<String> resp = getWithToken(path, token);
        assertThat(resp.getStatusCodeValue()).as(String.valueOf(resp.getBody())).isEqualTo(200);
        JsonNode json = body(resp);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private ResponseEntity<String> delete(String path, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    private void assertFieldSet(JsonNode node, Set<String> expected) {
        Set<String> actual = new HashSet<>();
        node.fieldNames().forEachRemaining(actual::add);
        assertThat(actual).isEqualTo(expected);
    }

    private List<String> tagNames(JsonNode articleRow) {
        List<String> names = new ArrayList<>();
        for (JsonNode tag : articleRow.path("tags")) {
            names.add(tag.path("name").asText());
        }
        return names;
    }

    private List<Long> likeIds(JsonNode records) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode row : records) {
            ids.add(row.path("articleId").asLong());
        }
        return ids;
    }

    private List<Long> commentIds(JsonNode records) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode row : records) {
            ids.add(row.path("commentId").asLong());
        }
        return ids;
    }

    private void setRejectReason(long articleId, String reason, LocalDateTime updateTime) {
        // 显式回写 update_time：article.update_time 带 ON UPDATE CURRENT_TIMESTAMP，避免改理由时被刷新
        jdbc.update("UPDATE article SET reject_reason = ?, update_time = ? WHERE id = ?",
                reason, Timestamp.valueOf(updateTime), articleId);
    }

    private void setRecordTime(String table, long userId, long articleId, LocalDateTime time) {
        jdbc.update("UPDATE " + table + " SET create_time = ? WHERE user_id = ? AND article_id = ?",
                Timestamp.valueOf(time), userId, articleId);
    }

    private void setCommentTime(long commentId, LocalDateTime time) {
        jdbc.update("UPDATE comment SET create_time = ? WHERE id = ?",
                Timestamp.valueOf(time), commentId);
    }

    private String commentJson(long articleId, String content) {
        return "{\"articleId\":" + articleId + ",\"content\":\"" + content + "\"}";
    }

    private long postComment(String token, long articleId, String content) throws Exception {
        ResponseEntity<String> resp = postJson("/api/comment", commentJson(articleId, content), token);
        assertThat(resp.getStatusCodeValue()).as(String.valueOf(resp.getBody())).isEqualTo(200);
        return body(resp).path("data").path("id").asLong();
    }
}