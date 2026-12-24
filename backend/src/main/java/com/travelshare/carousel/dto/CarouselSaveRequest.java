package com.travelshare.carousel.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

import lombok.Data;

/**
 * 轮播新增 / 修改入参。目标存在性、targetType 枚举、status 取值在 Service 校验。
 *
 * <p>不接受自由文本 link 字段：跳转只用 targetType + targetId 选择器（GDD FR-ADMIN-CAR-01）。
 */
@Data
public class CarouselSaveRequest {

    @NotBlank(message = "轮播图片不能为空")
    @Size(max = 255, message = "轮播图片地址过长")
    @Pattern(regexp = "^/uploads/.+", message = "轮播图片须为本站上传的相对路径")
    private String imgUrl;

    @NotBlank(message = "跳转目标类型不能为空")
    private String targetType;

    @NotNull(message = "跳转目标不能为空")
    private Long targetId;

    /** 可选整数，缺省按 0 处理。 */
    private Integer sort;

    /** 可选 0 / 1，缺省按 1 处理。 */
    private Integer status;
}