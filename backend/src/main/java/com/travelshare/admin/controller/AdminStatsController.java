package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.service.AdminStatsService;
import com.travelshare.admin.vo.AdminStatsChartsVO;
import com.travelshare.admin.vo.AdminStatsOverviewVO;
import com.travelshare.common.Result;

/**
 * 后台数据看板接口（FR-BOARD-01；/api/admin/** 由 JwtInterceptor 统一强制 ADMIN 档，游客 401、普通用户 403）。
 *
 * <p>P0：GET /api/admin/stats/overview（方案 §8.2，路径 / 结构 / 口径冻结不改）。
 * P1-2：GET /api/admin/stats/charts?days=7|30（方案 §十一 P1 扩展的聚合图表接口，纯 SQL 只读，不引入缓存）。
 */
@RestController
@RequestMapping("/api/admin/stats")
public class AdminStatsController {

    private final AdminStatsService adminStatsService;

    public AdminStatsController(AdminStatsService adminStatsService) {
        this.adminStatsService = adminStatsService;
    }

    @GetMapping("/overview")
    public Result<AdminStatsOverviewVO> overview() {
        return Result.ok(adminStatsService.overview());
    }

    @GetMapping("/charts")
    public Result<AdminStatsChartsVO> charts(@RequestParam(required = false) Integer days) {
        return Result.ok(adminStatsService.charts(days));
    }
}