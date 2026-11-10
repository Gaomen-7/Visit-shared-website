package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * V2 票 06 补的跨接口一致性断言：NFR-03「分页默认 pageSize = 10，上限 50」不是某一处的实现细节，
 * 而是全站列表接口的统一契约。六处列表各自持有上限常量（ArticleService / ArticleAuditService /
 * ArticleAuthoringService / UserRecordService / AdminUserService / AdminCommentService），
 * 本类用同一组夹具同时打这六个端点，验证「缺省 10 / 传 100 被截为 50」处处成立。
 *
 * <p>只从 HTTP 响应观察（records 条数），不读 service 常量，避免把实现细节当判据。
 */
class PaginationConsistencyApiTest extends ArticleTestSupport {

    private static final int FIXTURE = 55;
    private static final String STAMP = "2026-10-01 09:00:00";

    @Test
    void sixListEndpointsShareDefaultTenAndCapFifty() throws Exception {
        String authorToken = prepareFixture();
        String admin = adminToken();

        // 前台攻略列表 / 后台攻略审核列表 / 后台用户列表 / 后台评论列表 / 我的发布 / 我的收藏
        assertPaging("前台攻略列表", "/api/article/page", null);
        assertPaging("后台攻略列表", "/api/admin/article/page?status=2", admin);
        assertPaging("后台用户列表", "/api/admin/user/page", admin);
        assertPaging("后台评论列表", "/api/admin/comment/page", admin);
        assertPaging("我的发布", "/api/user/article/page", authorToken);
        assertPaging("我的收藏", "/api/user/collect/page", authorToken);
    }

    private void assertPaging(String label, String path, String token) throws Exception {
        JsonNode baseline = page(path, token, null);
        assertThat(baseline.path("records").size())
                .as("%s：缺省 pageSize 应返回 10 条", label)
                .isEqualTo(10);

        JsonNode atCap = page(path, token, 50);
        assertThat(atCap.path("records").size())
                .as("%s：pageSize=50 应原样返回 50 条（判据上限）", label)
                .isEqualTo(50);

        JsonNode capped = page(path, token, 100);
        assertThat(capped.path("records").size())
                .as("%s：pageSize=100 应被截为上限 50 条", label)
                .isEqualTo(50);
    }

    private JsonNode page(String path, String token, Integer pageSize) throws Exception {
        String url = path + (path.contains("?") ? "&" : "?") + "pageNum=1";
        if (pageSize != null) {
            url += "&pageSize=" + pageSize;
        }
        var response = getWithToken(url, token);
        assertThat(response.getStatusCodeValue()).as("GET %s 应返回 200", url).isEqualTo(200);
        return body(response).path("data");
    }

    // ------------------------------------------------------------------ 夹具

    private String prepareFixture() throws Exception {
        long author = registerWithToken("paging_author");
        String authorToken = tokenOf(author);

        // 55 篇前台可见攻略：列表 / 审核列表 / 我的发布 / 我的收藏四处都有足够基数。
        long firstArticleId = -1;
        for (int i = 0; i < FIXTURE; i++) {
            long id = insertApproved(author, String.format("分页一致性-%02d", i), STAMP);
            if (firstArticleId < 0) {
                firstArticleId = id;
            }
            // 我的收藏：同一作者收藏这 55 篇（uk(user_id, article_id) 天然防重）。
            jdbc.update("INSERT INTO collect_record (user_id, article_id, create_time) VALUES (?, ?, ?)",
                    author, id, STAMP);
        }
        // 后台评论列表：同一作者在第一篇下留 55 条未删评论。
        for (int i = 0; i < FIXTURE; i++) {
            jdbc.update("INSERT INTO comment (article_id, user_id, content, deleted, create_time)"
                    + " VALUES (?, ?, ?, 0, ?)", firstArticleId, author, String.format("分页一致性评论-%02d", i), STAMP);
        }
        // 后台用户列表：造 55 个普通用户（不走注册，避免 BCrypt 开销；本用例不登录它们）。
        for (int i = 0; i < FIXTURE; i++) {
            jdbc.update("INSERT INTO user (username, password, nickname, role, status, deleted)"
                    + " VALUES (?, ?, ?, 'USER', 1, 0)",
                    String.format("paging_user_%02d", i), "$2a$10$abcdefghijklmnopqrstuv", String.format("分页用户%02d", i));
        }
        return authorToken;
    }
}
