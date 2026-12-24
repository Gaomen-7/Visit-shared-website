package com.travelshare.carousel.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 后台轮播管理列表行。 */
@Data
@AllArgsConstructor
public class CarouselVO {

    private Long id;
    private String imgUrl;
    private String targetType;
    private Long targetId;
    private Integer sort;
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}