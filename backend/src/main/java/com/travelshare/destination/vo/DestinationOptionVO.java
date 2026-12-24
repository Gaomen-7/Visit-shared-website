package com.travelshare.destination.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 目的地选项（发布表单 / 筛选器最小字段集）。 */
@Data
@AllArgsConstructor
public class DestinationOptionVO {

    private Long id;
    private String name;
}