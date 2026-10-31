package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.dto.UserPageQuery;
import com.travelshare.admin.dto.UserPasswordResetRequest;
import com.travelshare.admin.dto.UserRoleRequest;
import com.travelshare.admin.dto.UserStatusRequest;
import com.travelshare.admin.service.AdminUserService;
import com.travelshare.admin.vo.AdminUserCardVO;
import com.travelshare.admin.vo.ResetPasswordVO;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 后台用户管理接口（ADMIN 档）：分页巡查、禁用/启用、重置密码、角色分配。
 */
@RestController
@RequestMapping("/api/admin/user")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping("/page")
    public Result<PageResult<AdminUserCardVO>> page(UserPageQuery query) {
        return Result.ok(adminUserService.page(query));
    }

    @PutMapping("/status")
    public Result<Void> changeStatus(@RequestBody UserStatusRequest request) {
        adminUserService.changeStatus(LoginUserContext.requireUserId(), request.getId(), request.getStatus());
        return Result.ok();
    }

    @PutMapping("/password/reset")
    public Result<ResetPasswordVO> resetPassword(@RequestBody UserPasswordResetRequest request) {
        String password = adminUserService.resetPassword(LoginUserContext.requireUserId(), request.getId());
        return Result.ok(new ResetPasswordVO(password));
    }

    @PutMapping("/role")
    public Result<Void> changeRole(@RequestBody UserRoleRequest request) {
        adminUserService.changeRole(LoginUserContext.requireUserId(), request.getId(), request.getRole());
        return Result.ok();
    }
}
