package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.service.AdminCommentService;
import com.travelshare.admin.vo.AdminCommentVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 后台评论治理（FR-ADMIN-COMMENT-01；ADMIN 档由 JwtInterceptor 统一校验）：
 * GET /api/admin/comment/page 与 DELETE /api/admin/comment/{id}。
 */
@RestController
@RequestMapping("/api/admin/comment")
public class AdminCommentController {

    private final AdminCommentService adminCommentService;

    public AdminCommentController(AdminCommentService adminCommentService) {
        this.adminCommentService = adminCommentService;
    }

    @GetMapping("/page")
    public Result<PageResult<AdminCommentVO>> page(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long articleId) {
        return Result.ok(adminCommentService.page(pageNum, pageSize, keyword, articleId));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminCommentService.delete(id);
        return Result.ok();
    }
}