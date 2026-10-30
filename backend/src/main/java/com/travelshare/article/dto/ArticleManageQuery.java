package com.travelshare.article.dto;

/**
 * 「我的发布」与后台审核列表共用的分页参数。
 *
 * <p>{@code status} 缺省 = 不按状态筛选；取值 0–4，超出范围按 400 拒绝。
 */
public class ArticleManageQuery {

    private Integer pageNum;
    private Integer pageSize;
    private Integer status;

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

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
