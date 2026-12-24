package com.travelshare.carousel.dto;

import javax.validation.constraints.NotNull;

import lombok.Data;

/** 轮播启用 / 停用切换入参。 */
@Data
public class CarouselStatusRequest {

    @NotNull(message = "状态不能为空")
    private Integer status;
}