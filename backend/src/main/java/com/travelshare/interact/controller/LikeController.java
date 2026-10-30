package com.travelshare.interact.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUserContext;
import com.travelshare.common.Result;
import com.travelshare.interact.service.InteractionService;
import com.travelshare.interact.vo.CountVO;

/**
 * 点赞写端点：/api/like 整档登录（拦截器三档），取消即物理删行。
 * 响应 data 只回最新 likeCount，前端就地刷新。
 */
@RestController
@RequestMapping("/api/like")
public class LikeController {

    private final InteractionService interactionService;

    public LikeController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    @PostMapping("/{articleId}")
    public Result<CountVO> like(@PathVariable Long articleId) {
        return Result.ok(interactionService.like(LoginUserContext.requireUserId(), articleId));
    }

    @DeleteMapping("/{articleId}")
    public Result<CountVO> unlike(@PathVariable Long articleId) {
        return Result.ok(interactionService.unlike(LoginUserContext.requireUserId(), articleId));
    }
}
