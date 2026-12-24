package com.travelshare.interact.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.interact.dto.CommentCreateRequest;
import com.travelshare.interact.service.CommentService;
import com.travelshare.interact.vo.CommentVO;

/**
 * 一级评论接口（FR-ACT-03 / FR-ACT-04，方案 §8.2）：POST /api/comment 发表、GET /api/comment 公开分页列表、
 * DELETE /api/comment/{id} 删除本人评论。GET 为公开档（JwtInterceptor 白名单已覆盖），写方法为登录档。
 */
@RestController
@RequestMapping("/api/comment")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @PostMapping
    public Result<CommentVO> create(@RequestBody CommentCreateRequest request) {
        return Result.ok(commentService.create(LoginUserContext.requireUserId(), request));
    }

    @GetMapping
    public Result<PageResult<CommentVO>> page(
            @RequestParam(required = false) Long articleId,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(commentService.page(articleId, pageNum, pageSize));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        commentService.delete(LoginUserContext.requireUserId(), id);
        return Result.ok();
    }
}