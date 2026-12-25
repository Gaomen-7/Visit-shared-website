package com.travelshare.user.vo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.travelshare.article.vo.ArticleTagVO;

import lombok.Data;

/**
 * 我的发布列表行（GET /api/user/article/page，FR-USER-04 / 方案 §8.3）。
 *
 * <p>五态全量（草稿 / 待审 / 通过 / 驳回 / 下架）均可见，已逻辑删除不返回；
 * 驳回 / 下架原因由 rejectReason 带出，四计数供作者查看；标签只装配未逻辑删除的标签
 * （GDD FR-ADMIN-TAG-01 / HLD §3.2 剪裁 3）。
 */
@Data
public class UserArticleVO {

    private Long id;
    private String title;
    private String coverImg;
    private Integer status;
    private String rejectReason;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    private Integer viewCount;
    private Integer likeCount;
    private Integer collectCount;
    private Integer commentCount;

    private Long destinationId;
    private String destinationName;
    private List<ArticleTagVO> tags = new ArrayList<>();
}