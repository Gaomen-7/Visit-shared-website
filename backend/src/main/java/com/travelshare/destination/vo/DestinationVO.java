package com.travelshare.destination.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 后台目的地管理列表行。 */
@Data
@AllArgsConstructor
public class DestinationVO {

    private Long id;
    private String name;
    private String coverImg;
    private String intro;
    private Integer sort;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}