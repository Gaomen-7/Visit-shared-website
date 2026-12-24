package com.travelshare.tag.dto;

import javax.validation.constraints.NotBlank;

import lombok.Data;

/** 标签新增 / 修改入参。trim 后长度（1–30）与重名在 Service 校验。 */
@Data
public class TagSaveRequest {

    @NotBlank(message = "标签名称不能为空")
    private String name;
}