package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.service.AdminStatsService;
import com.travelshare.admin.vo.AdminStatsOverviewVO;
import com.travelshare.common.Result;

/**
 * 后台数据看板接口（FR-BOARD-01；/api/admin/** 由 JwtInterceptor 统一强制 ADMIN 档，游客 401、普通用户 403）。
 *
 * <p>P0 仅一个只读接口：GET /api/admin/stats/overview（方案 §8.2）。
 * 方案 §十一 的 trend / topArticles / tagCloud / destinationRank / activeHour 为 P1 条件增强，不在 P0 承诺范围。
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
}