package com.travelshare.admin.vo;

import lombok.Data;

/**
 * 热门目的地 / 热门标签排行项（GET /api/admin/stats/charts，articleCount DESC, id ASC）。
 */
@Data
public class AdminRankItemVO {

    private Long id;
    private String name;
    private long articleCount;
}
