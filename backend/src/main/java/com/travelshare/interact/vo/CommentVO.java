package com.travelshare.interact.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 一级评论展示 VO（评论分页列表与发表评论返回）：作者仅取昵称 / 头像，不含账号敏感字段。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CommentVO {

    private Long id;
    private Long articleId;
    private Long authorId;
    private String authorNickname;
    private String authorAvatar;
    private String content;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}