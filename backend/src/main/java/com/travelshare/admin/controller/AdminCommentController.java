package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.dto.AdminCommentPageQuery;
import com.travelshare.admin.service.AdminCommentService;
import com.travelshare.admin.vo.AdminCommentCardVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 后台评论管理接口（ADMIN 档）：分页巡查与删除违规评论（逻辑删）。
 */
@RestController
@RequestMapping("/api/admin/comment")
public class AdminCommentController {

    private final AdminCommentService adminCommentService;

    public AdminCommentController(AdminCommentService adminCommentService) {
        this.adminCommentService = adminCommentService;
    }

    @GetMapping("/page")
    public Result<PageResult<AdminCommentCardVO>> page(AdminCommentPageQuery query) {
        return Result.ok(adminCommentService.page(query));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminCommentService.delete(id);
        return Result.ok();
    }
}
