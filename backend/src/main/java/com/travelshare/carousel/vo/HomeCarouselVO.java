package com.travelshare.carousel.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 首页轮播项最小字段集：前端按 targetType 路由到攻略详情或目的地聚合页。 */
@Data
@AllArgsConstructor
public class HomeCarouselVO {

    private String imgUrl;
    private String targetType;
    private Long targetId;
}