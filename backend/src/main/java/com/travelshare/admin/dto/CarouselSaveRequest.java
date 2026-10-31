package com.travelshare.admin.dto;

/**
 * 轮播新增 / 编辑的请求体：图片（可空）、跳转目标类型与对象、排序值、启用状态。
 *
 * <p>targetType 只接受 ARTICLE / DESTINATION；targetId 必须是仍存在且未逻辑删的对象，
 * 校验与归一化集中在 AdminCarouselService。
 */
public class CarouselSaveRequest {

    private String imgUrl;
    private String targetType;
    private Long targetId;
    private Integer sort;
    private Integer status;

    public String getImgUrl() {
        return imgUrl;
    }

    public void setImgUrl(String imgUrl) {
        this.imgUrl = imgUrl;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public void setTargetId(Long targetId) {
        this.targetId = targetId;
    }

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer sort) {
        this.sort = sort;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
