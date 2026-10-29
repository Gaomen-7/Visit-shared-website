package com.travelshare;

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
}
