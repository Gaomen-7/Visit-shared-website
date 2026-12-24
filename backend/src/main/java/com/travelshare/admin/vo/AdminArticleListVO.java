package com.travelshare.admin.vo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.travelshare.article.vo.ArticleTagVO;

import lombok.Data;

/** 后台攻略审核列表行（GET /api/admin/article/page）：五态全量未删攻略，带作者 / 目的地 / 标签与四计数。 */
@Data
public class AdminArticleListVO {

    private Long id;
    private String title;
    private String coverImg;
    private Long authorId;
    private String authorNickname;
    private Long destinationId;
    private String destinationName;
    private List<ArticleTagVO> tags = new ArrayList<>();
    private Integer status;
    private String rejectReason;
    private Integer viewCount;
    private Integer likeCount;
    private Integer collectCount;
    private Integer commentCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}