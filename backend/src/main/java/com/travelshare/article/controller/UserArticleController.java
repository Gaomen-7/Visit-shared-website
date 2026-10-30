package com.travelshare.article.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.dto.ArticleManageQuery;
import com.travelshare.article.service.ArticleAuthoringService;
import com.travelshare.article.vo.MyArticleCardVO;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 「我的发布」（登录档）：作者取 Token 解析后的 userId，端点不接受作者参数。
 */
@RestController
@RequestMapping("/api/user/article")
public class UserArticleController {

    private final ArticleAuthoringService authoringService;

    public UserArticleController(ArticleAuthoringService authoringService) {
        this.authoringService = authoringService;
    }

    @GetMapping("/page")
    public Result<PageResult<MyArticleCardVO>> page(ArticleManageQuery query) {
        return Result.ok(authoringService.myPage(LoginUserContext.requireUserId(), query));
    }
}
