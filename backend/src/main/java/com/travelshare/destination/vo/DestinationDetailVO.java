package com.travelshare.destination.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 目的地聚合页头部：简介与图片。coverImg 为空时前端展示占位图。 */
@Data
@AllArgsConstructor
public class DestinationDetailVO {

    private Long id;
    private String name;
    private String coverImg;
    private String intro;
}