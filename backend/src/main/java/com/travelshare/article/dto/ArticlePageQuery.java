package com.travelshare.article.dto;

/**
 * 攻略列表查询参数（GET /api/article/page）。
 *
 * <p>类型化字段由 Spring 绑定；类型不匹配会走 {@code BindException}，统一翻译成 400 信封。
 * 取值归一化（默认值、上限、裁剪）集中在 ArticleService，Controller 不重复判断。
 */
public class ArticlePageQuery {

    private Integer pageNum;
    private Integer pageSize;
    private String sort;
    private String keyword;
    private Long destinationId;
    private Long tagId;
    private Integer costMin;
    private Integer costMax;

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

    public String getSort() {
        return sort;
    }

    public void setSort(String sort) {
        this.sort = sort;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Long getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(Long destinationId) {
        this.destinationId = destinationId;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public Integer getCostMin() {
        return costMin;
    }

    public void setCostMin(Integer costMin) {
        this.costMin = costMin;
    }

    public Integer getCostMax() {
        return costMax;
    }

    public void setCostMax(Integer costMax) {
        this.costMax = costMax;
    }
}
