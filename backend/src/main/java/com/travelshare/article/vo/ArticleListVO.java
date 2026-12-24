package com.travelshare.article.vo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 攻略列表页行 VO（GET /api/article/page）：在攻略卡片 11 件基础上补目的地与标签，
 * 供列表页筛选结果展示；作者昵称来自 user 表基础字段，不含任何账号敏感信息。
 */
@Data
public class ArticleListVO {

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

    private Long destinationId;
    private String destinationName;
    private List<ArticleTagVO> tags = new ArrayList<>();
}