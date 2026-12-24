package com.travelshare.interact.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUserContext;
import com.travelshare.common.Result;
import com.travelshare.interact.service.InteractionService;
import com.travelshare.interact.vo.CollectStateVO;

/** 攻略收藏 / 取消收藏（FR-ACT-02，登录档，方案 §8.2）。 */
@RestController
@RequestMapping("/api/collect")
public class CollectController {

    private final InteractionService interactionService;

    public CollectController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    @PostMapping("/{articleId}")
    public Result<CollectStateVO> collect(@PathVariable Long articleId) {
        return Result.ok(interactionService.collect(LoginUserContext.requireUserId(), articleId));
    }

    @DeleteMapping("/{articleId}")
    public Result<CollectStateVO> cancel(@PathVariable Long articleId) {
        return Result.ok(interactionService.cancelCollect(LoginUserContext.requireUserId(), articleId));
    }
}