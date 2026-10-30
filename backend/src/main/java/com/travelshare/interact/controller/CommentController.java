package com.travelshare.interact.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUser;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.interact.dto.CommentCreateRequest;
import com.travelshare.interact.dto.CommentPageQuery;
import com.travelshare.interact.service.CommentService;
import com.travelshare.interact.vo.CommentVO;

/**
 * 一级评论接口：GET 为公开读路径（游客可读，带有效 Token 也填充上下文以算 mine）；
 * POST / DELETE 为登录档写路径（拦截器按方法分档，见 {@code JwtInterceptor#isPublicPath}）。
 */
@RestController
@RequestMapping("/api/comment")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    public Result<PageResult<CommentVO>> page(CommentPageQuery query) {
        return Result.ok(commentService.page(query, viewerId()));
    }

    @PostMapping
    public Result<CommentVO> create(@RequestBody CommentCreateRequest request) {
        return Result.ok(commentService.create(LoginUserContext.requireUserId(), request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        commentService.delete(LoginUserContext.requireUserId(), id);
        return Result.ok();
    }

    /** 游客（无 Token / 无效 Token）为 null，mine 视角由服务层统一算。 */
    private Long viewerId() {
        LoginUser loginUser = LoginUserContext.get();
        return loginUser == null ? null : loginUser.getUserId();
    }
}
