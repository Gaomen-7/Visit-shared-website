package com.travelshare.admin.vo;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 后台数据看板基础版总览（GET /api/admin/stats/overview，GDD FR-BOARD-01 / SRS FR-BOARD-01）。
 *
 * <p>口径（完全对齐 GDD FR-BOARD-01，未自创指标）：
 * <ul>
 *   <li>{@code userCount} 用户总数：{@code user.deleted = 0} 的全部注册用户（不区分角色与启用 / 禁用态）；</li>
 *   <li>{@code articleCount} 攻略总数：{@code article.deleted = 0} 的全状态攻略（管道视角，五态都计）；</li>
 *   <li>{@code todayUserCount} 今日新增用户：未删用户中 {@code create_time} 为服务端当日零点起；</li>
 *   <li>{@code todayArticleCount} 今日新增攻略：未删攻略中 {@code create_time} 为服务端当日零点起；</li>
 *   <li>{@code hotArticles} 热门攻略 TOP10：仅前台可见攻略（{@code status = 2 AND deleted = 0}），最热公式排序。</li>
 * </ul>
 * 数值字段为原始类型 {@code long}，空库恒返回 0 绝不 null；{@code hotArticles} 恒为非 null 列表，无数据返回 {@code []}。
 */
@Data
public class AdminStatsOverviewVO {

    private long userCount;
    private long articleCount;
    private long todayUserCount;
    private long todayArticleCount;
    private List<AdminHotArticleVO> hotArticles = new ArrayList<>();
}