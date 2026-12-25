package com.travelshare.admin.vo;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 后台可视化看板图表聚合（GET /api/admin/stats/charts，P1-2）。
 *
 * <p>四个列表字段恒非 null：空库 / 无数据时 trend 为 days 条全 0 连续日期、五态分布为 5 项全 0、
 * destinationRank 与 tagRank 为 {@code []}；数值字段原始 long 恒非 null。
 */
@Data
public class AdminStatsChartsVO {

    private List<AdminTrendItemVO> trend = new ArrayList<>();
    private List<AdminStatusCountVO> articleStatusDistribution = new ArrayList<>();
    private List<AdminRankItemVO> destinationRank = new ArrayList<>();
    private List<AdminRankItemVO> tagRank = new ArrayList<>();
}
