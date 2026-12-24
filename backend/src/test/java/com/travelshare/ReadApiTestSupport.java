package com.travelshare;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * 读侧集成测试共用造数工具：直接走 jdbc 预置任意状态（五态 / 逻辑删 / 计数 / 时间）的攻略，
 * 覆盖写接口无法构造的组合（如已删除的通过态攻略、同时间同热度的破缺场景）。
 */
abstract class ReadApiTestSupport extends IntegrationTestBase {

    protected static final String DEFAULT_COVER = "/uploads/202612/cover.jpg";

    protected long insertDestination(String name, int sort, int deleted) {
        return insertKey("INSERT INTO destination (name, cover_img, intro, sort, deleted) VALUES (?, ?, ?, ?, ?)",
                name, "/uploads/202612/dst.jpg", name + "简介", sort, deleted);
    }

    protected long insertDestination(String name) {
        return insertDestination(name, 0, 0);
    }

    protected long insertTag(String name, int deleted) {
        return insertKey("INSERT INTO tag (name, deleted) VALUES (?, ?)", name, deleted);
    }

    protected long insertTag(String name) {
        return insertTag(name, 0);
    }

    protected void linkTag(long articleId, long tagId) {
        jdbc.update("INSERT INTO article_tag (article_id, tag_id) VALUES (?, ?)", articleId, tagId);
    }

    /** 最小造数：指定作者 / 目的地 / 标题 / 纯文本副本 / 状态 / 删除旗标，其余字段用常规默认值。 */
    protected long insertArticle(long userId, Long destinationId, String title, String contentText, int status,
            int deleted) {
        return insertArticle(userId, destinationId, title, "<p>" + contentText + "</p>", contentText, 3, 1500,
                0, 0, 0, 0, status, deleted, LocalDateTime.now());
    }

    protected long insertArticle(long userId, Long destinationId, String title, String content, String contentText,
            Integer days, Integer cost, int viewCount, int likeCount, int collectCount, int commentCount,
            int status, int deleted, LocalDateTime createTime) {
        return insertKey("INSERT INTO article (user_id, destination_id, title, content, content_text, cover_img, "
                + "days, cost, view_count, like_count, collect_count, comment_count, status, deleted, "
                + "create_time, update_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, destinationId, title, content, contentText, DEFAULT_COVER, days, cost, viewCount,
                likeCount, collectCount, commentCount, status, deleted, Timestamp.valueOf(createTime),
                Timestamp.valueOf(createTime));
    }

    protected void insertLikeRecord(long userId, long articleId) {
        jdbc.update("INSERT INTO like_record (user_id, article_id) VALUES (?, ?)", userId, articleId);
    }

    protected void insertCollectRecord(long userId, long articleId) {
        jdbc.update("INSERT INTO collect_record (user_id, article_id) VALUES (?, ?)", userId, articleId);
    }

    protected long insertKey(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}