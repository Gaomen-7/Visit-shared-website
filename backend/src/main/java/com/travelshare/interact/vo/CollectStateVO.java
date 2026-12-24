package com.travelshare.interact.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 收藏 / 取消收藏后的状态与最新计数（FR-ACT-02）。 */
@Data
@AllArgsConstructor
public class CollectStateVO {

    private Long articleId;
    private boolean collected;
    private Integer collectCount;
}