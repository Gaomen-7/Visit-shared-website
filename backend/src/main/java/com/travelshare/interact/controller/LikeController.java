package com.travelshare.interact.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUserContext;
import com.travelshare.common.Result;
import com.travelshare.interact.service.InteractionService;
import com.travelshare.interact.vo.LikeStateVO;

/** 攻略点赞 / 取消点赞（FR-ACT-01，登录档，方案 §8.2）。 */
@RestController
@RequestMapping("/api/like")
public class LikeController {

    private final InteractionService interactionService;

    public LikeController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    @PostMapping("/{articleId}")
    public Result<LikeStateVO> like(@PathVariable Long articleId) {
        return Result.ok(interactionService.like(LoginUserContext.requireUserId(), articleId));
    }

    @DeleteMapping("/{articleId}")
    public Result<LikeStateVO> cancel(@PathVariable Long articleId) {
        return Result.ok(interactionService.cancelLike(LoginUserContext.requireUserId(), articleId));
    }
}