package com.travelshare.article.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/** 攻略卡片 VO（方案 §8.4：热门 / 最新区块与目的地聚合页列表三处统一，共 11 件）。 */
@Data
public class ArticleCardVO {

    private Long id;
    private String title;
    private String coverImg;
    private String authorNickname;
    private Integer viewCount;
    private Integer likeCount;
    private Integer collectCount;
    private Integer commentCount;
    private Integer days;
    private Integer cost;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}