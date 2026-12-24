package com.travelshare.interact.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 点赞 / 取消点赞后的状态与最新计数（FR-ACT-01）。 */
@Data
@AllArgsConstructor
public class LikeStateVO {

    private Long articleId;
    private boolean liked;
    private Integer likeCount;
}