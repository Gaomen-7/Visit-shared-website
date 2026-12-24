package com.travelshare.article.dto;

import lombok.Data;

/** 攻略读侧查询条件（FR-ART-02 / FR-ART-03）：由 Service 校验并归一后交给 Mapper。 */
@Data
public class ArticleQuery {

    private Long destinationId;
    private Long tagId;

    /** 已 trim、截断并转义 LIKE 通配符后的关键词；null 表示不按关键词过滤。 */
    private String keywordLike;

    private Integer minCost;
    private Integer maxCost;

    /** true = 最热排序；false = 最新排序（默认）。 */
    private boolean hot;
}