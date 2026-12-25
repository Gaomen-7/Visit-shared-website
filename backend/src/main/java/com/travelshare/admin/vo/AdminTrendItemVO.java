package com.travelshare.admin.vo;

import lombok.Data;

/**
 * 近 N 天新增趋势单日项（GET /api/admin/stats/charts）。
 */
@Data
public class AdminTrendItemVO {

    /** 服务端本地自然日 yyyy-MM-dd。 */
    private String date;
    private long userCount;
    private long articleCount;
}
