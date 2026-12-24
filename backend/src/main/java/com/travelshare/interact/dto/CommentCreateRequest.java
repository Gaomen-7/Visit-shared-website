package com.travelshare.interact.dto;

import lombok.Data;

/** 发表一级评论入参（FR-ACT-03）。parentId 不接收：P0 恒为一级评论（HLD §3.2 剪裁 1）。 */
@Data
public class CommentCreateRequest {

    private Long articleId;

    private String content;
}