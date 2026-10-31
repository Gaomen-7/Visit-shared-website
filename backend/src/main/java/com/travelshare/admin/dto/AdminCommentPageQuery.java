package com.travelshare.admin.dto;

/**
 * 后台评论分页查询参数（GET /api/admin/comment/page）。
 *
 * <p>keyword 模糊匹配评论内容（不匹配作者）；缺省 = 不筛选。
 * 分页归一化与校验集中在 AdminCommentService。
 */
public class AdminCommentPageQuery {

    private Integer pageNum;
    private Integer pageSize;
    private String keyword;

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

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}
