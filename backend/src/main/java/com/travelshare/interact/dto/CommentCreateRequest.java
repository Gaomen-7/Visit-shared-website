package com.travelshare.interact.dto;

/**
 * 发表一级评论的请求体（POST /api/comment）。
 *
 * <p>取值规则（trim 后 1–500 字符）由 CommentService 统一执行，Controller 不重复判断。
 */
public class CommentCreateRequest {

    private Long articleId;

    private String content;

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
