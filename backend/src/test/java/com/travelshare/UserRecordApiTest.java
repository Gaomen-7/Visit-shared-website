package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 03：个人中心三 Tab（A6 半边）——我的收藏 / 我的点赞 / 评论记录。
 *
 * <p>造数一律 JDBC 直插 like_record / collect_record / comment 行（三张表已就位），
 * 不依赖点赞 / 收藏 / 评论写路径端点；所有判据仍只从 HTTP 响应观察（接缝保持为 1）：
 * 分页结构、可见性过滤后的 total、排序、五件 / 六件字段与 camelCase、登录档 401。
 */
class UserRecordApiTest extends ArticleTestSupport {

    // ---------------------------------------------------------------- 收藏

    @Test
    void collectRecordsCarryFiveCamelCaseFields() throws Exception {
        long me = registerWithToken("recme");
        long myArticle = insertArticle(me, 1L, "我的收藏-有封面", "正文", "正文", "/uploads/cover.png",
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long coverless = insertArticle(me, 1L, "我的收藏-无封面", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-02 09:00:00");
        insertCollect(me, myArticle, "2026-10-03 09:00:00");
        insertCollect(me, coverless, "2026-10-05 11:00:00");

        JsonNode data = recordPage(me, "collect", "");
        assertThat(data.path("total").asLong()).isEqualTo(2);

        JsonNode card = data.path("records").get(0);
        assertThat(fieldNames(card)).as("收藏记录五件字段").containsExactlyInAnyOrder(
                "articleId", "title", "coverImg", "authorNickname", "recordTime");
        assertThat(card.path("articleId").asLong()).isEqualTo(coverless);
        assertThat(card.path("title").asText()).isEqualTo("我的收藏-无封面");
        assertThat(card.path("coverImg").isNull()).isTrue();
        assertThat(card.path("authorNickname").asText()).isEqualTo("recme");
        assertThat(card.path("recordTime").asText()).isEqualTo("2026-10-05 11:00:00");

        JsonNode withCover = findByArticleId(data, myArticle);
        assertThat(withCover.path("coverImg").asText()).isEqualTo("/uploads/cover.png");
    }

    @Test
    void collectSortsByRecordTimeThenRecordIdDesc() throws Exception {
        long me = registerWithToken("recsort");
        long first = insertApproved(me, "收藏排序-先", "2026-10-01 09:00:00");
        long second = insertApproved(me, "收藏排序-中", "2026-10-01 09:00:00");
        long third = insertApproved(me, "收藏排序-后", "2026-10-01 09:00:00");
        long newer = insertApproved(me, "收藏排序-最新", "2026-10-01 09:00:00");

        // 先插的 id 小：同一条记录时间下按记录 id DESC 破缺，后插的排前面。
        insertCollect(me, first, "2026-10-01 09:00:00");
        insertCollect(me, second, "2026-10-01 09:00:00");
        insertCollect(me, third, "2026-10-01 09:00:00");
        insertCollect(me, newer, "2026-10-05 09:00:00");

        assertThat(articleIds(recordPage(me, "collect", "")))
                .containsExactly(newer, third, second, first);
    }

    @Test
    void collectRowsOfInvisibleArticlesDisappearAndTotalFollows() throws Exception {
        long me = registerWithToken("recvisible");
        long approved = insertApproved(me, "可见的攻略", "2026-10-01 09:00:00");
        long pending = insertWithStatus(me, "待审的攻略", PENDING, null);
        long rejected = insertWithStatus(me, "驳回的攻略", REJECTED, "请补充目的地");
        long off = insertWithStatus(me, "下架的攻略", OFF, "含广告");
        long draft = insertWithStatus(me, "草稿的攻略", DRAFT, null);
        long logicallyDeleted = insertArticle(me, 1L, "已删的攻略", "正文", "正文", "/uploads/x.png",
                3, 1000, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        for (long id : List.of(approved, pending, rejected, off, draft, logicallyDeleted)) {
            insertCollect(me, id, "2026-10-01 09:00:00");
        }

        JsonNode data = recordPage(me, "collect", "");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(articleIds(data)).containsExactly(approved);

        // 由通过 → 下架：条目直接从列表消失，total 同步为过滤后条数（不做灰显）。
        jdbc.update("UPDATE article SET status = ?, reject_reason = ? WHERE id = ?", OFF, "含广告", approved);
        JsonNode afterOff = recordPage(me, "collect", "");
        assertThat(afterOff.path("total").asLong()).isZero();
        assertThat(afterOff.path("records").size()).isZero();

        // 待审 → 通过：条目回到列表（total 同步为过滤后条数）。
        jdbc.update("UPDATE article SET status = ? WHERE id = ?", APPROVED, pending);
        assertThat(recordPage(me, "collect", "").path("total").asLong()).isEqualTo(1);

        // 逻辑删同样消失。
        jdbc.update("UPDATE article SET deleted = 1 WHERE id = ?", pending);
        JsonNode afterDelete = recordPage(me, "collect", "");
        assertThat(afterDelete.path("total").asLong()).isZero();
        assertThat(afterDelete.path("records").size()).isZero();
    }

    @Test
    void onlyOwnCollectRecordsAppear() throws Exception {
        long me = registerWithToken("recown");
        long other = registerWithToken("recother");
        long shared = insertApproved(me, "共玩的攻略", "2026-10-01 09:00:00");
        long othersOnly = insertApproved(other, "他人独享的攻略", "2026-10-01 09:00:00");

        insertCollect(me, shared, "2026-10-01 09:00:00");
        insertCollect(other, shared, "2026-10-02 09:00:00");
        insertCollect(other, othersOnly, "2026-10-03 09:00:00");

        assertThat(articleIds(recordPage(me, "collect", ""))).containsExactly(shared);
        assertThat(articleIds(recordPage(other, "collect", "")))
                .containsExactlyInAnyOrder(othersOnly, shared);
    }

    @Test
    void collectAgainAfterCancelLandsAtTopAsNewRow() throws Exception {
        long me = registerWithToken("recagain");
        long a = insertApproved(me, "再收藏-A", "2026-10-01 09:00:00");
        long b = insertApproved(me, "再收藏-B", "2026-10-01 09:00:00");

        insertCollect(me, a, "2026-10-01 09:00:00");
        insertCollect(me, b, "2026-10-02 09:00:00");
        assertThat(articleIds(recordPage(me, "collect", ""))).containsExactly(b, a);

        // 取消收藏（物理删行）后再收藏生成新行，排到最前。
        jdbc.update("DELETE FROM collect_record WHERE user_id = ? AND article_id = ?", me, a);
        assertThat(articleIds(recordPage(me, "collect", ""))).containsExactly(b);

        insertCollect(me, a, "2026-10-06 09:00:00");
        assertThat(articleIds(recordPage(me, "collect", ""))).containsExactly(a, b);
    }

    // ---------------------------------------------------------------- 点赞

    @Test
    void likeRecordsCarryFiveFieldsAndFollowVisibility() throws Exception {
        long me = registerWithToken("reclike");
        long author = registerWithToken("reclikeauthor");
        long visible = insertArticle(author, 1L, "点赞-可见", "正文", "正文", "/uploads/l.png",
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long off = insertWithStatus(author, "点赞-下架", OFF, "含广告");
        long rejected = insertWithStatus(author, "点赞-驳回", REJECTED, "内容不合规");

        insertLike(me, visible, "2026-10-04 09:00:00");
        insertLike(me, off, "2026-10-05 09:00:00");
        insertLike(me, rejected, "2026-10-06 09:00:00");

        JsonNode data = recordPage(me, "like", "");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        JsonNode card = data.path("records").get(0);
        assertThat(fieldNames(card)).as("点赞记录五件字段").containsExactlyInAnyOrder(
                "articleId", "title", "coverImg", "authorNickname", "recordTime");
        assertThat(card.path("articleId").asLong()).isEqualTo(visible);
        assertThat(card.path("title").asText()).isEqualTo("点赞-可见");
        assertThat(card.path("coverImg").asText()).isEqualTo("/uploads/l.png");
        assertThat(card.path("authorNickname").asText()).isEqualTo("reclikeauthor");
        assertThat(card.path("recordTime").asText()).isEqualTo("2026-10-04 09:00:00");
    }

    @Test
    void likeSortsByRecordTimeThenRecordIdDescAndDropsDeletedArticles() throws Exception {
        long me = registerWithToken("reclikesort");
        long a = insertApproved(me, "点赞排序-A", "2026-10-01 09:00:00");
        long b = insertApproved(me, "点赞排序-B", "2026-10-01 09:00:00");
        long c = insertApproved(me, "点赞排序-C", "2026-10-01 09:00:00");

        insertLike(me, a, "2026-10-01 09:00:00");
        insertLike(me, b, "2026-10-01 09:00:00");
        insertLike(me, c, "2026-10-03 09:00:00");
        assertThat(articleIds(recordPage(me, "like", ""))).containsExactly(c, b, a);

        jdbc.update("UPDATE article SET deleted = 1 WHERE id = ?", c);
        JsonNode after = recordPage(me, "like", "");
        assertThat(after.path("total").asLong()).isEqualTo(2);
        assertThat(articleIds(after)).containsExactly(b, a);
    }

    // ------------------------------------------------------------ 评论记录

    @Test
    void commentRecordsCarrySixFieldsAndHideDeletedComments() throws Exception {
        long me = registerWithToken("reccomment");
        long author = registerWithToken("reccommentauthor");
        long covered = insertArticle(author, 1L, "评论-有封面", "正文", "正文", "/uploads/c.png",
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long coverless = insertArticle(author, 1L, "评论-无封面", "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        long deletedArticle = insertArticle(author, 1L, "评论-攻略已删", "正文", "正文", "/uploads/d.png",
                3, 1000, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        long keptComment = insertComment(me, covered, "很棒的行程", 0, "2026-10-02 09:00:00");
        long selfDeleted = insertComment(me, coverless, "发错了", 1, "2026-10-03 09:00:00");
        insertComment(me, deletedArticle, "攻略已删，我的评论也不该出现", 0, "2026-10-04 09:00:00");

        JsonNode data = recordPage(me, "comment", "");
        assertThat(data.path("total").asLong()).isEqualTo(1);
        assertThat(data.path("records").get(0).path("commentId").asLong()).isEqualTo(keptComment);

        JsonNode card = data.path("records").get(0);
        assertThat(fieldNames(card)).as("评论记录六件字段").containsExactlyInAnyOrder(
                "commentId", "articleId", "articleTitle", "articleCoverImg", "content", "commentTime");
        assertThat(card.path("articleId").asLong()).isEqualTo(covered);
        assertThat(card.path("articleTitle").asText()).isEqualTo("评论-有封面");
        assertThat(card.path("articleCoverImg").asText()).isEqualTo("/uploads/c.png");
        assertThat(card.path("content").asText()).isEqualTo("很棒的行程");
        assertThat(card.path("commentTime").asText()).isEqualTo("2026-10-02 09:00:00");

        // 自删评论从评论记录消失（FR-ACT-04 联动判据）；行仍留库。
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, selfDeleted))
                .isEqualTo(1);
        jdbc.update("UPDATE comment SET deleted = 1 WHERE id = ?", keptComment);
        assertThat(recordPage(me, "comment", "").path("records").size()).isZero();
    }

    @Test
    void commentRecordsSortByCommentTimeThenIdDescAndOnlyOwn() throws Exception {
        long me = registerWithToken("recctsort");
        long other = registerWithToken("recctother");
        long article = insertApproved(me, "评论排序攻略", "2026-10-01 09:00:00");

        long first = insertComment(me, article, "第一条", 0, "2026-10-01 09:00:00");
        long second = insertComment(other, article, "他人的评论", 0, "2026-10-02 09:00:00");
        long third = insertComment(me, article, "第二条", 0, "2026-10-05 09:00:00");

        JsonNode data = recordPage(me, "comment", "");
        assertThat(data.path("total").asLong()).isEqualTo(2);
        assertThat(commentIds(data)).containsExactly(third, first);
        assertThat(commentIds(data)).doesNotContain(second);
    }

    // ---------------------------------------------------------- 分页与登录档

    @Test
    void eachListPaginatesIndependentlyWithDefaultTenAndCapFifty() throws Exception {
        long me = registerWithToken("recpaging");
        List<Long> collectIds = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            long article = insertApproved(me, String.format("分页收藏-%02d", i), "2026-10-01 09:00:00");
            collectIds.add(article);
            insertCollect(me, article, String.format("2026-10-01 09:%02d:00", i));
        }
        List<Long> likeIds = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            long article = insertApproved(me, String.format("分页点赞-%02d", i), "2026-10-01 09:00:00");
            likeIds.add(article);
            insertLike(me, article, String.format("2026-10-01 09:0%d:00", i));
        }
        for (int i = 1; i <= 5; i++) {
            long article = insertApproved(me, String.format("分页评论-%02d", i), "2026-10-01 09:00:00");
            insertComment(me, article, "评论" + i, 0, String.format("2026-10-01 09:0%d:00", i));
        }

        JsonNode collect = recordPage(me, "collect", "");
        assertThat(collect.path("records").size()).as("默认 pageSize = 10").isEqualTo(10);
        assertThat(collect.path("total").asLong()).isEqualTo(12);
        assertThat(collect.path("pages").asLong()).isEqualTo(2);
        assertThat(recordPage(me, "collect", "?pageNum=2").path("records").size()).isEqualTo(2);

        JsonNode like = recordPage(me, "like", "");
        assertThat(like.path("records").size()).isEqualTo(3);
        assertThat(like.path("total").asLong()).isEqualTo(3);

        JsonNode comment = recordPage(me, "comment", "");
        assertThat(comment.path("records").size()).isEqualTo(5);

        // 上限 50 截断（不报错）：造 60 条收藏，pageSize=100 也只回 50，pages = 2。
        for (int i = 13; i <= 60; i++) {
            long article = insertApproved(me, String.format("分页收藏-%02d", i), "2026-10-01 09:00:00");
            insertCollect(me, article, String.format("2026-10-02 09:%02d:00", i % 60));
        }
        JsonNode capped = recordPage(me, "collect", "?pageSize=100");
        assertThat(capped.path("records").size()).as("pageSize 上限 50 截断").isEqualTo(50);
        assertThat(capped.path("total").asLong()).isEqualTo(60);
        assertThat(capped.path("pages").asLong()).isEqualTo(2);
    }

    @Test
    void invalidPagingParametersAreRejected() throws Exception {
        long me = registerWithToken("recbadpaging");
        for (String endpoint : List.of("collect", "like", "comment")) {
            assertErrorEnvelope(recordGet(me, endpoint, "?pageNum=0"), 400);
            assertErrorEnvelope(recordGet(me, endpoint, "?pageNum=-1"), 400);
            assertErrorEnvelope(recordGet(me, endpoint, "?pageSize=0"), 400);
            assertErrorEnvelope(recordGet(me, endpoint, "?pageSize=-5"), 400);
        }
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        for (String endpoint : List.of("collect", "like", "comment")) {
            assertErrorEnvelope(getWithToken("/api/user/" + endpoint + "/page", null), 401);
        }
    }

    // ------------------------------------------------------------------- 工具

    private void insertCollect(long userId, long articleId, String createTime) {
        jdbc.update("INSERT INTO collect_record (user_id, article_id, create_time) VALUES (?, ?, ?)",
                userId, articleId, createTime);
    }

    private void insertLike(long userId, long articleId, String createTime) {
        jdbc.update("INSERT INTO like_record (user_id, article_id, create_time) VALUES (?, ?, ?)",
                userId, articleId, createTime);
    }

    private long insertComment(long userId, long articleId, String content, int deleted, String createTime) {
        jdbc.update("INSERT INTO comment (article_id, user_id, content, deleted, create_time)"
                        + " VALUES (?, ?, ?, ?, ?)",
                articleId, userId, content, deleted, createTime);
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM comment WHERE user_id = ? AND article_id = ?", Long.class, userId, articleId);
    }

    /** 记录条目的字段名集合（逐件核对方案 §8.3 定案的字段与 camelCase 形态）。 */
    private List<String> fieldNames(JsonNode card) {
        List<String> names = new ArrayList<>();
        card.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private JsonNode recordPage(long userId, String endpoint, String query) throws Exception {
        ResponseEntity<String> response = recordGet(userId, endpoint, query);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(json.path("code").asInt()).isEqualTo(200);
        return json.path("data");
    }

    private ResponseEntity<String> recordGet(long userId, String endpoint, String query) throws Exception {
        String normalized = query != null && query.startsWith("?") ? query.substring(1) : query;
        URI uri = UriComponentsBuilder.fromPath("/api/user/" + endpoint + "/page")
                .query(normalized).build().encode().toUri();
        return rest.exchange(uri, HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(tokenOf(userId))), String.class);
    }

    private List<Long> articleIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("articleId").asLong()));
        return ids;
    }

    private List<Long> commentIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("commentId").asLong()));
        return ids;
    }

    private JsonNode findByArticleId(JsonNode data, long articleId) {
        for (JsonNode node : data.path("records")) {
            if (node.path("articleId").asLong() == articleId) {
                return node;
            }
        }
        throw new AssertionError("记录中不存在 articleId " + articleId);
    }
}
