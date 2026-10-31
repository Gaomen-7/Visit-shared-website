package com.travelshare.destination.vo;

/**
 * 首页轮播行（H2，公开档）：只暴露前台消费所需三字段。
 *
 * <p>{@code imgUrl} 可空，缺失时前端走占位图；{@code targetType} 二值
 * ARTICLE / DESTINATION，{@code targetId} 指向对应表主键。不返回后台的
 * sort / status / deleted——首页只展示启用未删项，排序已由服务端完成。
 */
public class HomeCarouselVO {

    private String imgUrl;
    private String targetType;
    private Long targetId;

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
}
