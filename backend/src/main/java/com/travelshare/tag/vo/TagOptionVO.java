package com.travelshare.tag.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 标签选项（前台筛选器 / 发布表单最小字段集）。 */
@Data
@AllArgsConstructor
public class TagOptionVO {

    private Long id;
    private String name;
}