package com.travelshare.destination.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 首页热门目的地（方案 §8.4）：前台可见攻略数 DESC，并列 id ASC，固定取 6 个。 */
@Data
@AllArgsConstructor
public class HotDestinationVO {

    private Long id;
    private String name;
    private String coverImg;
    private Integer articleCount;
}