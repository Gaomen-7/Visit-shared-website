package com.travelshare.user.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 我的评论记录列表行（GET /api/user/comment/page，FR-USER-05 / 方案 §8.3）。
 *
 * <p>commentId / articleId / articleTitle / articleCoverImg / content / commentTime；
 * content 为我的评论原文，commentTime = comment.create_time。
 */
@Data
public class UserCommentVO {

    private Long commentId;
    private Long articleId;
    private String articleTitle;
    private String articleCoverImg;
    private String content;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime commentTime;
}