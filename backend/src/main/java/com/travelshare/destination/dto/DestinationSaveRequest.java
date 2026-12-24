package com.travelshare.destination.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

import lombok.Data;

/**
 * 目的地新增 / 修改入参。
 *
 * <p>name 的 trim 后长度（1–50）与重名在 Service 校验，保证「首尾空格不计入长度」。
 */
@Data
public class DestinationSaveRequest {

    @NotBlank(message = "目的地名称不能为空")
    private String name;

    /** 只接受空值或本站上传产物（/uploads/ 开头），禁止外链与伪协议注入。 */
    @Size(max = 255, message = "封面图地址过长")
    @Pattern(regexp = "^(|/uploads/.*)$", message = "封面图地址不合法")
    private String coverImg;

    @Size(max = 500, message = "目的地简介长度不能超过 500 个字符")
    private String intro;

    /** 可选整数，缺省按 0 处理。 */
    private Integer sort;
}