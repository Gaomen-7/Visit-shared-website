package com.travelshare.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.travelshare.admin.mapper.AdminStatsMapper;
import com.travelshare.admin.vo.AdminDailyCountVO;
import com.travelshare.admin.vo.AdminHotArticleVO;
import com.travelshare.admin.vo.AdminRankItemVO;
import com.travelshare.admin.vo.AdminStatsChartsVO;
import com.travelshare.admin.vo.AdminStatsOverviewVO;
import com.travelshare.admin.vo.AdminStatusCountVO;
import com.travelshare.admin.vo.AdminTrendItemVO;
import com.travelshare.common.BizException;

/**
 * 后台数据看板 · 基础版总览业务（FR-BOARD-01 / SRS FR-BOARD-01）。
 *
 * <p>纯只读：全部指标由 {@link AdminStatsMapper} 的 SQL 聚合直接产出（COUNT / ORDER BY ... LIMIT），
 * 不将整表拉回内存，不写库、不引入 Redis 或汇总表（P0；方案 §十一 的四维度分析为 P1 条件增强，不在本票范围）。
 * 服务端本地自然日边界：{@code [当日 00:00:00, 次日 00:00:00)}。
 */
@Service
public class AdminStatsService {

    /** 热门攻略 TOP 条数（GDD FR-BOARD-01：TOP10）。 */
    public static final int HOT_ARTICLE_LIMIT = 10;

    /** 图表默认天数、允许天数、目的地 TOP 条数与标签 TOP 条数（P1-2 契约）。 */
    public static final int DEFAULT_CHART_DAYS = 7;
    public static final int DESTINATION_RANK_LIMIT = 8;
    public static final int TAG_RANK_LIMIT = 10;

    private static final String[] STATUS_LABELS = {"草稿", "待审", "已通过", "已驳回", "已下架"};

    private final AdminStatsMapper adminStatsMapper;

    public AdminStatsService(AdminStatsMapper adminStatsMapper) {
        this.adminStatsMapper = adminStatsMapper;
    }

    public AdminStatsOverviewVO overview() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime tomorrowStart = todayStart.plusDays(1);

        AdminStatsOverviewVO vo = new AdminStatsOverviewVO();
        vo.setUserCount(adminStatsMapper.countUsers());
        vo.setArticleCount(adminStatsMapper.countArticles());
        vo.setTodayUserCount(adminStatsMapper.countUsersCreatedBetween(todayStart, tomorrowStart));
        vo.setTodayArticleCount(adminStatsMapper.countArticlesCreatedBetween(todayStart, tomorrowStart));

        List<AdminHotArticleVO> hotArticles = adminStatsMapper.selectHotArticles(HOT_ARTICLE_LIMIT);
        vo.setHotArticles(hotArticles == null ? Collections.emptyList() : hotArticles);
        return vo;
    }

    /**
     * 可视化看板四维度聚合（P1-2）：days 仅允许 7 或 30（缺省 7），非法值 400（先于查库）。
     *
     * <p>纯 SQL 只读聚合 + 服务端补齐：trend 固定连续 days 天升序补 0、五态固定 5 项补 0，
     * 与 {@link #overview()} 的今日新增与未删攻略总数严格同口径；不引入任何缓存。
     */
    public AdminStatsChartsVO charts(Integer days) {
        int windowDays = days == null ? DEFAULT_CHART_DAYS : days;
        if (windowDays != 7 && windowDays != 30) {
            throw new BizException(400, "days 参数不合法，仅支持 7 或 30");
        }

        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(windowDays - 1L);
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        Map<String, Long> userByDate = new HashMap<>();
        for (AdminDailyCountVO row : nullSafe(adminStatsMapper.selectUserDailyCounts(start, end))) {
            userByDate.put(row.getDate(), row.getCount());
        }
        Map<String, Long> articleByDate = new HashMap<>();
        for (AdminDailyCountVO row : nullSafe(adminStatsMapper.selectArticleDailyCounts(start, end))) {
            articleByDate.put(row.getDate(), row.getCount());
        }

        List<AdminTrendItemVO> trend = new ArrayList<>(windowDays);
        for (int i = 0; i < windowDays; i++) {
            String date = startDate.plusDays(i).toString();
            AdminTrendItemVO item = new AdminTrendItemVO();
            item.setDate(date);
            item.setUserCount(userByDate.getOrDefault(date, 0L));
            item.setArticleCount(articleByDate.getOrDefault(date, 0L));
            trend.add(item);
        }

        long[] statusCounts = new long[STATUS_LABELS.length];
        for (AdminStatusCountVO row : nullSafe(adminStatsMapper.selectArticleStatusCounts())) {
            if (row.getStatus() >= 0 && row.getStatus() < STATUS_LABELS.length) {
                statusCounts[row.getStatus()] = row.getCount();
            }
        }
        List<AdminStatusCountVO> distribution = new ArrayList<>(STATUS_LABELS.length);
        for (int status = 0; status < STATUS_LABELS.length; status++) {
            AdminStatusCountVO item = new AdminStatusCountVO();
            item.setStatus(status);
            item.setLabel(STATUS_LABELS[status]);
            item.setCount(statusCounts[status]);
            distribution.add(item);
        }

        List<AdminRankItemVO> destinationRank = adminStatsMapper.selectDestinationRank(DESTINATION_RANK_LIMIT);
        List<AdminRankItemVO> tagRank = adminStatsMapper.selectTagRank(TAG_RANK_LIMIT);

        AdminStatsChartsVO vo = new AdminStatsChartsVO();
        vo.setTrend(trend);
        vo.setArticleStatusDistribution(distribution);
        vo.setDestinationRank(nullSafe(destinationRank));
        vo.setTagRank(nullSafe(tagRank));
        return vo;
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? Collections.<T>emptyList() : list;
    }
}