package com.travelshare.interact.dto;

/**
 * 评论列表查询参数（GET /api/comment?articleId&pageNum&pageSize）。
 *
 * <p>类型化字段由 Spring 绑定；分页归一化（默认 10、上限 50、非法值 400）集中在 CommentService，
 * 与 ArticleService 的归一化口径一致。
 */
public class CommentPageQuery {

    private Long articleId;

    private Integer pageNum;

    private Integer pageSize;

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }
}
