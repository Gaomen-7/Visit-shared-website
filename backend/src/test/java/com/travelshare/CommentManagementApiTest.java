package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 03：后台评论管理（AD2）——分页巡查、所属攻略定位、删除违规评论。
 *
 * <p>接缝只有 HTTP：真启动应用 + 真 MySQL 测试库 + TestRestTemplate。
 * JDBC 只做造数（五种状态 / 已删攻略夹具、精确 create_time 的评论行）与终态核对
 * （deleted 旗标、comment_count、行留库），判据仍从 HTTP 响应观察。
 */
class CommentManagementApiTest extends ArticleTestSupport {

    // ------------------------------------------------------------- 分页巡查

    /** 关键词只模糊匹配评论内容；行含内容、评论人昵称与用户名、时间、所属攻略四字段。 */
    @Test
    void pageFiltersByContentAndReturnsDocumentedFields() throws Exception {
        long alpha = registerWithToken("cmgfilter_a");
        long beta = registerWithToken("cmgfilter_b");
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "巡查昵称甲", alpha);
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "巡查昵称乙", beta);
        long articleId = insertApproved(alpha, "评论管理定位攻略", "2026-10-01 09:00:00");

        insertComment(articleId, alpha, "内容甲-好评", "2026-10-01 10:00:00");
        insertComment(articleId, beta, "内容乙-广告", "2026-10-01 10:01:00");
        insertComment(articleId, alpha, "内容丙-无关", "2026-10-01 10:02:00");

        JsonNode filtered = adminPage("keyword=广告");
        assertThat(filtered.path("total").asLong()).isEqualTo(1);
        JsonNode row = filtered.path("records").get(0);
        assertThat(row.path("content").asText()).isEqualTo("内容乙-广告");
        assertThat(row.path("authorNickname").asText()).isEqualTo("巡查昵称乙");
        assertThat(row.path("authorUsername").asText()).isEqualTo("cmgfilter_b");
        assertThat(row.path("createTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(row.path("articleId").asLong()).isEqualTo(articleId);
        assertThat(row.path("articleTitle").asText()).isEqualTo("评论管理定位攻略");
        assertThat(row.path("articleStatus").asInt()).isEqualTo(APPROVED);
        assertThat(row.path("articleDeleted").asInt()).isZero();
        assertThat(row.path("deleted").asInt()).isZero();

        // 关键词不匹配作者昵称 / 用户名，只查评论内容。
        assertThat(adminPage("keyword=巡查昵称甲").path("total").asLong()).isZero();
        assertThat(adminPage("keyword=cmgfilter_a").path("total").asLong()).isZero();
        // 无关键词返回全集，按发表时间倒序。
        assertThat(recordContents(adminPage(""))).containsExactly("内容丙-无关", "内容乙-广告", "内容甲-好评");
    }

    /** 分页基线：默认 10、上限 50 截断；pageNum / pageSize < 1 → 400。 */
    @Test
    void pageBaselineAndInvalidPagingAreRejected() throws Exception {
        long author = registerWithToken("cmgpage");
        long articleId = insertApproved(author, "评论分页攻略", "2026-10-01 09:00:00");
        for (int i = 0; i < 12; i++) {
            insertComment(articleId, author, String.format("巡查分页-%02d", i),
                    String.format("2026-10-01 09:00:%02d", i));
        }

        JsonNode page1 = adminPage("keyword=巡查分页");
        assertThat(page1.path("records").size()).isEqualTo(10);
        assertThat(page1.path("total").asLong()).isEqualTo(12);
        assertThat(page1.path("pages").asLong()).isEqualTo(2);
        assertThat(adminPage("keyword=巡查分页&pageNum=2").path("records").size()).isEqualTo(2);

        assertErrorEnvelope(adminGet("/api/admin/comment/page", "pageNum=0"), 400);
        assertErrorEnvelope(adminGet("/api/admin/comment/page", "pageSize=0"), 400);
    }

    // --------------------------------------------------------- 后台全集标注

    /** 已删评论留在列表并带 deleted=1；挂在已删攻略下的评论带 articleDeleted=1。 */
    @Test
    void deletedCommentsAndDeletedArticlesAreMarked() throws Exception {
        long author = registerWithToken("cmgmark");
        long liveArticle = insertApproved(author, "在架攻略", "2026-10-01 09:00:00");
        long deletedArticle = insertArticle(author, 1L, "已删攻略", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-01 09:00:00");

        long deletedComment = insertComment(liveArticle, author, "曾被删的评论", "2026-10-01 10:00:00");
        // 模拟作者自删：行留库、计数恒等。
        jdbc.update("UPDATE comment SET deleted = 1 WHERE id = ?", deletedComment);
        jdbc.update("UPDATE article SET comment_count = comment_count - 1 WHERE id = ?", liveArticle);
        long orphanComment = insertComment(deletedArticle, author, "挂在已删攻略下", "2026-10-01 10:01:00");

        JsonNode data = adminPage("");
        assertThat(data.path("total").asLong()).isEqualTo(2);

        JsonNode orphanRow = rowOf(data, orphanComment);
        assertThat(orphanRow.path("deleted").asInt()).isZero();
        assertThat(orphanRow.path("articleId").asLong()).isEqualTo(deletedArticle);
        assertThat(orphanRow.path("articleDeleted").asInt()).isEqualTo(1);
        assertThat(orphanRow.path("articleStatus").asInt()).isEqualTo(APPROVED);

        JsonNode deletedRow = rowOf(data, deletedComment);
        assertThat(deletedRow.path("deleted").asInt()).isEqualTo(1);
        assertThat(deletedRow.path("articleDeleted").asInt()).isZero();
    }

    // ------------------------------------------------------------------- 删除

    /** 删除后前台立即不可见、comment_count −1、行留库；重复删除 / 不存在 → 400。 */
    @Test
    void deleteHidesCommentDecrementsCountAndRejectsRepeat() throws Exception {
        long author = registerWithToken("cmgdelete");
        long articleId = insertApproved(author, "删除评论攻略", "2026-10-01 09:00:00");
        long target = insertComment(articleId, author, "待删除的违规评论", "2026-10-01 10:00:00");
        long kept = insertComment(articleId, author, "保留的正常评论", "2026-10-01 10:01:00");
        assertThat(commentCount(articleId)).isEqualTo(2);

        ResponseEntity<String> deleted = deleteAdminComment(target);
        assertThat(deleted.getStatusCodeValue()).isEqualTo(200);
        JsonNode envelope = body(deleted);
        assertThat(envelope.path("code").asInt()).isEqualTo(200);
        assertThat(envelope.path("data").isNull() || envelope.path("data").isMissingNode()).isTrue();

        // 前台读路径立即不可见，计数同步 −1（JdbcTemplate 直查）。
        JsonNode front = body(getWithToken("/api/comment?articleId=" + articleId, null)).path("data");
        assertThat(recordIds(front)).containsExactly(kept);
        assertThat(front.path("total").asLong()).isEqualTo(1);
        assertThat(commentCount(articleId)).isEqualTo(1);

        // 行留库、deleted=1；后台列表可见并带标注。
        assertThat(jdbc.queryForObject("SELECT deleted FROM comment WHERE id = ?", Integer.class, target))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE id = ?", Integer.class, target))
                .isEqualTo(1);
        assertThat(rowOf(adminPage(""), target).path("deleted").asInt()).isEqualTo(1);

        // 重复删除与删除不存在的评论都是业务错误，且不产生重复扣减。
        assertErrorEnvelope(deleteAdminComment(target), 400);
        assertErrorEnvelope(deleteAdminComment(999999L), 400);
        assertThat(commentCount(articleId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE deleted = 1", Integer.class))
                .isEqualTo(1);
    }

    /** 下架 / 已删攻略下的评论同样可被管理员删除（治理不受攻略可见性前置约束）。 */
    @Test
    void adminCanDeleteCommentUnderInvisibleArticle() throws Exception {
        long author = registerWithToken("cmgoff");
        long offArticle = insertWithStatus(author, "下架攻略", OFF, "已下架");
        long draftArticle = insertWithStatus(author, "草稿攻略", DRAFT, null);
        insertComment(offArticle, author, "下架攻略下的评论", "2026-10-01 10:00:00");
        insertComment(draftArticle, author, "草稿攻略下的评论", "2026-10-01 10:01:00");

        for (long id : recordIds(adminPage(""))) {
            assertThat(deleteAdminComment(id).getStatusCodeValue()).isEqualTo(200);
        }
        assertThat(jdbc.queryForObject("SELECT comment_count FROM article WHERE id = ?",
                Integer.class, offArticle)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE deleted = 0", Integer.class))
                .isZero();
    }

    // ------------------------------------------------------------------- 工具

    private JsonNode adminPage(String query) throws Exception {
        ResponseEntity<String> response = adminGet("/api/admin/comment/page", query);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private ResponseEntity<String> adminGet(String path, String query) throws Exception {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(path);
        if (query != null && !query.isEmpty()) {
            builder.query(query);
        }
        return rest.exchange(builder.build().encode().toUri(), HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(adminToken())), String.class);
    }

    private ResponseEntity<String> deleteAdminComment(long id) throws Exception {
        HttpHeaders headers = bearerHeaders(adminToken());
        return rest.exchange("/api/admin/comment/" + id, HttpMethod.DELETE,
                new HttpEntity<>(headers), String.class);
    }

    /** 造数：精确 create_time 的评论行，并同步 comment_count（保证计数与未删行恒等）。 */
    private long insertComment(long articleId, long userId, String content, String createTime) {
        jdbc.update("INSERT INTO comment (article_id, user_id, content, parent_id, deleted, create_time)"
                + " VALUES (?, ?, ?, NULL, 0, ?)", articleId, userId, content, createTime);
        jdbc.update("UPDATE article SET comment_count = comment_count + 1 WHERE id = ?", articleId);
        return jdbc.queryForObject("SELECT id FROM comment WHERE article_id = ? AND content = ?",
                Long.class, articleId, content);
    }

    private int commentCount(long articleId) {
        return jdbc.queryForObject("SELECT comment_count FROM article WHERE id = ?", Integer.class, articleId);
    }

    private JsonNode rowOf(JsonNode data, long commentId) {
        for (JsonNode node : data.path("records")) {
            if (node.path("id").asLong() == commentId) {
                return node;
            }
        }
        throw new AssertionError("列表中找不到评论 " + commentId);
    }

    private List<String> recordContents(JsonNode data) {
        List<String> contents = new ArrayList<>();
        data.path("records").forEach(node -> contents.add(node.path("content").asText()));
        return contents;
    }

    private List<Long> recordIds(JsonNode data) {
        List<Long> ids = new ArrayList<>();
        data.path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }
}
