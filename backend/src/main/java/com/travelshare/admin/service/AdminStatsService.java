package com.travelshare.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

import com.travelshare.admin.mapper.AdminStatsMapper;
import com.travelshare.admin.vo.AdminHotArticleVO;
import com.travelshare.admin.vo.AdminStatsOverviewVO;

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
}