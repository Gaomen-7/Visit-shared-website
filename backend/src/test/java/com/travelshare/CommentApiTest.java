package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 02：一级评论闭环（A5）——评论表、读公开写登录、正序分页与自删。
 *
 * <p>接缝只有 HTTP：真启动应用 + 真 MySQL 测试库 + TestRestTemplate。
 * JDBC 只做两件事：造数（带精确 create_time 的评论行、五态与已删攻略夹具）与终态核对
 * （comment_count、deleted=1 行留库）。所有判据仍从 HTTP 响应观察。
 */
class CommentApiTest extends ArticleTestSupport {

    // ---------------------------------------------------------------- 内容规则

    /** 空 / 纯空格 / 超 500 → 400；1 与 500 边界可发表且存储的是 trim 后的内容。 */
    @Test
    void contentMustBeOneToFiveHundredAfterTrim() throws Exception {
        long userId = registerWithToken("cmtcontent");
        long articleId = insertApproved(userId, "评论内容边界", "2026-10-01 09:00:00");

        assertErrorEnvelope(postComment(commentJson(articleId, null), tokenOf(userId)), 400);
        assertErrorEnvelope(postComment(commentJson(articleId, ""), tokenOf(userId)), 400);
        assertErrorEnvelope(postComment(commentJson(articleId, "   "), tokenOf(userId)), 400);
        assertErrorEnvelope(postComment(commentJson(articleId, "a".repeat(501)), tokenOf(userId)), 400);

        ResponseEntity<String> single = postComment(commentJson(articleId, "  一字评论  "), tokenOf(userId));
        assertThat(single.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(single).path("data").path("content").asText()).isEqualTo("一字评论");

        assertThat(postComment(commentJson(articleId, "a".repeat(500)), tokenOf(userId))
                .getStatusCodeValue()).isEqualTo(200);
        assertThat(commentCount(articleId)).isEqualTo(2);
    }

    // --------------------------------------------------- 读路径同样受可见性约束

    /**
     * 评论列表是公开详情页的一部分，但**评论区不得成为可见性后门**：
     * 对草稿 / 待审 / 驳回 / 下架 / 已逻辑删的攻略查评论，与详情读路径同口径返回 404
     * 「内容不存在或不可见」，游客与登录用户都一样。
     */
    @Test
    void commentListRespectsFrontVisibility() throws Exception {
        long author = registerWithToken("cmtleak");
        long approved = insertApproved(author, "可读-通过", "2026-10-01 09:00:00");
        long draft = insertWithStatus(author, "可读-草稿", DRAFT, null);
        long pending = insertWithStatus(author, "可读-待审", PENDING, null);
        long rejected = insertWithStatus(author, "可读-驳回", REJECTED, "内容不合规");
        long off = insertWithStatus(author, "可读-下架", OFF, "已下架");
        long deleted = insertArticle(author, 1L, "可读-已删", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        // 给每一篇都造一条评论行，确保「非可见攻略确实有评论数据」——否则 404 可能只是空列表。
        insertComment(approved, author, "通过攻略下的评论", "2026-10-01 10:00:00");
        for (long id : new long[] {draft, pending, rejected, off, deleted}) {
            jdbc.update("INSERT INTO comment (article_id, user_id, content, parent_id, deleted, create_time)"
                    + " VALUES (?, ?, ?, NULL, 0, ?)", id, author, "不可见攻略下的评论", "2026-10-01 10:00:00");
        }

        JsonNode visible = guestCommentPage(approved, 1, 10);
        assertThat(visible.path("total").asInt()).isEqualTo(1);

        // 参数校验优先于可见性判定：不可见攻略 + 非法分页仍返回 400（不被 404 掩盖）。
        assertErrorEnvelope(getComments("articleId=" + draft + "&pageNum=0&pageSize=10", null), 400);
        assertErrorEnvelope(getComments("articleId=" + draft + "&pageNum=1&pageSize=0", null), 400);

        // 登录用户（任意注册用户）视角同样 404：评论正文不因带有 Token 而外泄
        long viewer = registerWithToken("cmtleakviewer");
        for (long id : new long[] {draft, pending, rejected, off, deleted}) {
            assertErrorEnvelope(getComments("articleId=" + id + "&pageNum=1&pageSize=10", null), 404);
            assertErrorEnvelope(
                    getComments("articleId=" + id + "&pageNum=1&pageSize=10", tokenOf(viewer)), 404);
        }
    }

    // ------------------------------------------------------- 仅前台可见攻略可评

    /** 草稿 / 待审 / 驳回 / 下架 / 已逻辑删逐态拒绝；仅通过态可发表。 */
    @Test
    void onlyFrontVisibleArticleAcceptsComment() throws Exception {
        long userId = registerWithToken("cmtvisible");
        long approved = insertApproved(userId, "可评-通过", "2026-10-01 09:00:00");
        long draft = insertWithStatus(userId, "可评-草稿", DRAFT, null);
        long pending = insertWithStatus(userId, "可评-待审", PENDING, null);
        long rejected = insertWithStatus(userId, "可评-驳回", REJECTED, "内容不合规");
        long off = insertWithStatus(userId, "可评-下架", OFF, "已下架");
        long deleted = insertArticle(userId, 1L, "可评-已删", "正文", "正文", null,
                3, 1000, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        for (long id : List.of(draft, pending, rejected, off, deleted)) {
            assertErrorEnvelope(postComment(commentJson(id, "不该发表成功"), tokenOf(userId)), 400);
        }

        assertThat(postComment(commentJson(approved, "通过态可评"), tokenOf(userId))
                .getStatusCodeValue()).isEqualTo(200);
        // 被拒的五个目标都不该留下评论行。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment", Integer.class)).isEqualTo(1);
    }

    // --------------------------------------------------------- 正序分页与可见性

    /** 发表后立刻出现在列表正序末位；列表按 create_time 正序、同秒按 id 破缺，翻页稳定。 */
    @Test
    void listIsAscendingAndPaginatesStably() throws Exception {
        long userId = registerWithToken("cmtorder");
        long articleId = insertApproved(userId, "评论正序分页", "2026-10-01 09:00:00");

        // 造数：10 条精确秒级递增的评论，占满第一页（默认 10）。
        List<Long> seeded = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            seeded.add(insertComment(articleId, userId, String.format("种子评论-%02d", i),
                    String.format("2026-10-01 09:00:%02d", i)));
        }

        // 通过 HTTP 发表两条：系统时间晚于种子，落在第二页且按 id 破缺稳定。
        long firstNew = postCommentOk(articleId, "发表评论-甲", tokenOf(userId));
        long secondNew = postCommentOk(articleId, "发表评论-乙", tokenOf(userId));

        JsonNode page1 = guestCommentPage(articleId, 1, 10);
        assertThat(recordIds(page1)).containsExactlyElementsOf(seeded);
        assertThat(page1.path("total").asLong()).isEqualTo(12);
        assertThat(page1.path("pages").asLong()).isEqualTo(2);

        JsonNode page2 = guestCommentPage(articleId, 2, 10);
        assertThat(recordIds(page2)).containsExactly(firstNew, secondNew);
        // 刚发表的两条都在末位：正序 = 最早的在前，最新的是最后一条。
        assertThat(recordIds(page2).get(recordIds(page2).size() - 1)).isEqualTo(secondNew);

        // 翻页稳定：同一页重复取两次结果完全一致。
        assertThat(recordIds(guestCommentPage(articleId, 2, 10))).containsExactly(firstNew, secondNew);
        assertThat(commentCount(articleId)).isEqualTo(12);
    }

    /** 分页参数：默认 10；上限 50 截断；pageNum / pageSize < 1 → 400；articleId 缺失 → 400。 */
    @Test
    void pageQueryNormalization() throws Exception {
        long userId = registerWithToken("cmtpage");
        long articleId = insertApproved(userId, "评论分页参数", "2026-10-01 09:00:00");
        for (int i = 0; i < 12; i++) {
            insertComment(articleId, userId, String.format("分页评论-%02d", i),
                    String.format("2026-10-01 09:00:%02d", i));
        }

        assertThat(guestCommentPage(articleId, 1, 10).path("records").size()).isEqualTo(10);
        assertThat(guestCommentPage(articleId, 1, 100).path("records").size()).isEqualTo(12);

        assertErrorEnvelope(getComments("articleId=" + articleId + "&pageNum=0", null), 400);
        assertErrorEnvelope(getComments("articleId=" + articleId + "&pageSize=0", null), 400);
        assertErrorEnvelope(getComments("pageNum=1&pageSize=10", null), 400);
    }

    // ------------------------------------------------------------- 读公开写登录

    /** 游客 GET 200（mine 全 false）；写路径无 Token → 401。 */
    @Test
    void guestCanReadButCannotWrite() throws Exception {
        long userId = registerWithToken("cmtguest");
        long articleId = insertApproved(userId, "游客可读评论", "2026-10-01 09:00:00");
        long commentId = postCommentOk(articleId, "游客应能看到的评论", tokenOf(userId));

        ResponseEntity<String> guestList = getComments("articleId=" + articleId, null);
        assertThat(guestList.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(guestList).path("data");
        assertThat(recordIds(data)).containsExactly(commentId);
        data.path("records").forEach(node -> assertThat(node.path("mine").asBoolean()).isFalse());

        assertErrorEnvelope(postComment(commentJson(articleId, "无 Token 发表"), null), 401);
        assertErrorEnvelope(deleteComment(commentId, null), 401);
        // 读公开不影响写：无 Token 的写被拦在拦截器，不会产生评论行。
        assertThat(commentCount(articleId)).isEqualTo(1);
    }

    // --------------------------------------------------------------- mine 三视角

    /** mine 标记：本人 true、他人 false、游客视角全 false；发表响应 mine=true。 */
    @Test
    void mineFlagDependsOnViewer() throws Exception {
        long author = registerWithToken("cmtmine10");
        long other = registerWithToken("cmtmine20");
        long articleId = insertApproved(author, "评论 mine 标记", "2026-10-01 09:00:00");

        long mineComment = postCommentOk(articleId, "本人的评论", tokenOf(author));
        long othersComment = postCommentOk(articleId, "他人的评论", tokenOf(other));

        JsonNode authorView = body(getComments("articleId=" + articleId, tokenOf(author))).path("data");
        assertThat(mineOf(authorView, mineComment)).isTrue();
        assertThat(mineOf(authorView, othersComment)).isFalse();

        JsonNode otherView = body(getComments("articleId=" + articleId, tokenOf(other))).path("data");
        assertThat(mineOf(otherView, mineComment)).isFalse();
        assertThat(mineOf(otherView, othersComment)).isTrue();

        JsonNode guestView = body(getComments("articleId=" + articleId, null)).path("data");
        assertThat(mineOf(guestView, mineComment)).isFalse();
        assertThat(mineOf(guestView, othersComment)).isFalse();
    }

    // ------------------------------------------------------------------- 自删

    /** 自删：前台不再显示、comment_count −1、行留库（deleted=1）；重复删 400；删他人 403。 */
    @Test
    void authorDeleteHidesCommentAndKeepsRow() throws Exception {
        long author = registerWithToken("cmtauthor");
        long other = registerWithToken("cmtother20");
        long articleId = insertApproved(author, "自删评论攻略", "2026-10-01 09:00:00");

        long mineComment = postCommentOk(articleId, "待删除的评论", tokenOf(author));
        long othersComment = postCommentOk(articleId, "别人的评论", tokenOf(other));
        assertThat(commentCount(articleId)).isEqualTo(2);

        // 删他人评论 → 403，且不改变任何数据。
        assertErrorEnvelope(deleteComment(mineComment, tokenOf(other)), 403);
        assertThat(commentCount(articleId)).isEqualTo(2);
        assertThat(recordIds(body(getComments("articleId=" + articleId, null)).path("data")))
                .containsExactly(mineComment, othersComment);

        // 本人自删 → 200；前台消失、计数 −1、行留库 deleted=1。
        assertThat(deleteComment(mineComment, tokenOf(author)).getStatusCodeValue()).isEqualTo(200);
        assertThat(recordIds(body(getComments("articleId=" + articleId, null)).path("data")))
                .containsExactly(othersComment);
        assertThat(commentCount(articleId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, mineComment))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE id = ?", Integer.class, mineComment))
                .isEqualTo(1);

        // 重复删 / 删不存在的评论 → 400。
        assertErrorEnvelope(deleteComment(mineComment, tokenOf(author)), 400);
        assertErrorEnvelope(deleteComment(999999L, tokenOf(author)), 400);
        assertThat(commentCount(articleId)).isEqualTo(1);
    }

    /**
     * 自删只判评论归属，不叠加攻略可见性前置：攻略被下架后作者仍能删自己的评论（FR-ACT-04 的「自删无前置」）。
     */
    @Test
    void authorCanStillDeleteOwnCommentAfterArticleOffShelf() throws Exception {
        long author = registerWithToken("cmtoffshelf");
        long articleId = insertApproved(author, "下架后自删评论", "2026-10-01 09:00:00");
        long commentId = postCommentOk(articleId, "下架前发表的评论", tokenOf(author));

        jdbc.update("UPDATE article SET status = ? WHERE id = ?", OFF, articleId);

        assertThat(deleteComment(commentId, tokenOf(author)).getStatusCodeValue()).isEqualTo(200);
        assertThat(commentCount(articleId)).isZero();
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, commentId))
                .isEqualTo(1);
    }

    // ---------------------------------------------------------------- 测试助手

    private String commentJson(long articleId, String content) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("articleId", articleId);
        body.put("content", content);
        return objectMapper.writeValueAsString(body);
    }

    private ResponseEntity<String> postComment(String json, String token) {
        return postJson("/api/comment", json, token);
    }

    private ResponseEntity<String> getComments(String query, String token) {
        return getWithToken("/api/comment?" + query, token);
    }

    private ResponseEntity<String> deleteComment(long id, String token) {
        HttpHeaders headers = token == null ? new HttpHeaders() : bearerHeaders(token);
        return rest.exchange("/api/comment/" + id, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    /** 发表并断言 200，返回新评论 id。 */
    private long postCommentOk(long articleId, String content, String token) throws Exception {
        ResponseEntity<String> response = postComment(commentJson(articleId, content), token);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("mine").asBoolean()).isTrue();
        assertThat(data.path("content").asText()).isEqualTo(content.trim());
        return data.path("id").asLong();
    }

    private JsonNode guestCommentPage(long articleId, int pageNum, int pageSize) throws Exception {
        ResponseEntity<String> response = getComments(
                "articleId=" + articleId + "&pageNum=" + pageNum + "&pageSize=" + pageSize, null);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private List<Long> recordIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }

    private boolean mineOf(JsonNode data, long commentId) {
        for (JsonNode node : data.path("records")) {
            if (node.path("id").asLong() == commentId) {
                return node.path("mine").asBoolean();
            }
        }
        throw new AssertionError("列表中找不到评论 " + commentId);
    }

    private int commentCount(long articleId) {
        return jdbc.queryForObject("SELECT comment_count FROM article WHERE id = ?", Integer.class, articleId);
    }

    /** 造数：精确 create_time 的评论行，并同步 comment_count（保证计数与未删行恒等）。 */
    private long insertComment(long articleId, long userId, String content, String createTime) {
        jdbc.update("INSERT INTO comment (article_id, user_id, content, parent_id, deleted, create_time)"
                + " VALUES (?, ?, ?, NULL, 0, ?)", articleId, userId, content, createTime);
        jdbc.update("UPDATE article SET comment_count = comment_count + 1 WHERE id = ?", articleId);
        return jdbc.queryForObject("SELECT id FROM comment WHERE article_id = ? AND content = ?",
                Long.class, articleId, content);
    }
}
