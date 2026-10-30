package com.travelshare.article.vo;

/** 发布 / 编辑成功后的最小回执：新 id 与迁移后的当前状态。 */
public class ArticleSaveVO {

    private Long id;
    private Integer status;

    public ArticleSaveVO() {
    }

    public ArticleSaveVO(Long id, Integer status) {
        this.id = id;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
