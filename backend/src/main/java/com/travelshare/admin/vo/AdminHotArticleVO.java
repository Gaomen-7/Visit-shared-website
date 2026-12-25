package com.travelshare.admin.vo;

import lombok.Data;

/**
 * 后台数据看板 · 热门攻略 TOP10 行（GET /api/admin/stats/overview，GDD FR-BOARD-01）。
 *
 * <p>仅前台可见攻略（{@code status = 2 AND deleted = 0}），最热公式排序
 * （GDD §0.5：{@code like_count + collect_count DESC, view_count DESC, id DESC}）。
 */
@Data
public class AdminHotArticleVO {

    private Long id;
    private String title;
    private String coverImg;
    private String authorNickname;
    private Integer viewCount;
    private Integer likeCount;
    private Integer collectCount;
}