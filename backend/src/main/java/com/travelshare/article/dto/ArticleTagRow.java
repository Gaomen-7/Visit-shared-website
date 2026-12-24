package com.travelshare.article.dto;

import lombok.Data;

/** 批量装配标签用的关联行：article_id + 有效标签 id/name。 */
@Data
public class ArticleTagRow {

    private Long articleId;
    private Long id;
    private String name;
}