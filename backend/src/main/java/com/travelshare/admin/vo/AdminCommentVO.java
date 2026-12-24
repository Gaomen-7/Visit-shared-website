package com.travelshare.admin.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 后台评论治理列表行（GET /api/admin/comment/page，FR-ADMIN-COMMENT-01）：
 * 仅未删评论；JOIN 评论者昵称头像与所属攻略标题。所属攻略已逻辑删除时仍带出标题，
 * 并用 articleDeleted = 1 标注（GDD §5「含已逻辑删除攻略的溯源」）。
 */
@Data
public class AdminCommentVO {

    private Long id;
    private Long articleId;
    private String articleTitle;
    private Integer articleStatus;
    private Integer articleDeleted;
    private Long authorId;
    private String authorNickname;
    private String authorAvatar;
    private String content;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}