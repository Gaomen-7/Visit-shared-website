package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.service.AdminDashboardService;
import com.travelshare.admin.vo.AdminDashboardOverviewVO;
import com.travelshare.common.Result;

/**
 * 后台数据看板接口（ADMIN 档）：单一 overview 聚合，纯只读（AD4）。
 */
@RestController
@RequestMapping("/api/admin/stats")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    public AdminDashboardController(AdminDashboardService adminDashboardService) {
        this.adminDashboardService = adminDashboardService;
    }

    @GetMapping("/overview")
    public Result<AdminDashboardOverviewVO> overview() {
        return Result.ok(adminDashboardService.overview());
    }
}
