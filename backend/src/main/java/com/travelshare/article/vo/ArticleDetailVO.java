package com.travelshare.article.vo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 攻略详情 VO（FR-ART-04）。公开读路径仅返回 status=2 的攻略并累加浏览量；
 * 作者本人预览非通过态攻略时原样返回 status / rejectReason 供前端渲染状态横幅，且不计浏览量。
 */
@Data
public class ArticleDetailVO {

    private Long id;
    private String title;

    /** 已过 HtmlSanitizer 白名单过滤的富文本正文。 */
    private String content;

    private String coverImg;

    private Long destinationId;
    private String destinationName;

    private List<ArticleTagVO> tags = new ArrayList<>();

    private Long authorId;
    private String authorNickname;
    private String authorAvatar;

    private Integer days;
    private Integer cost;
    private Integer viewCount;
    private Integer likeCount;
    private Integer collectCount;
    private Integer commentCount;

    private Integer status;
    private String rejectReason;

    /** 当前登录用户是否已点赞 / 已收藏；游客与未登录恒为 false。 */
    private boolean liked;
    private boolean collected;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}