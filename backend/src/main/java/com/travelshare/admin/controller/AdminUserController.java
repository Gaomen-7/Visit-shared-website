package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.dto.AdminUserStatusRequest;
import com.travelshare.admin.service.AdminUserService;
import com.travelshare.admin.vo.AdminUserVO;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 后台用户管理（FR-ADMIN-USER-01；ADMIN 档由 JwtInterceptor 统一校验）：
 * GET /api/admin/user/page（方案 §8.2 定案路径）与 PUT /api/admin/user/{id}/status。
 */
@RestController
@RequestMapping("/api/admin/user")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping("/page")
    public Result<PageResult<AdminUserVO>> page(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        return Result.ok(adminUserService.page(pageNum, pageSize, keyword, status));
    }

    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id,
            @RequestBody(required = false) AdminUserStatusRequest request) {
        adminUserService.updateStatus(LoginUserContext.requireUserId(), id,
                request == null ? null : request.getStatus());
        return Result.ok();
    }
}