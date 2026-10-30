package com.travelshare.article.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.dto.ArticleSaveRequest;
import com.travelshare.article.service.ArticleAuthoringService;
import com.travelshare.article.service.ArticleService;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.article.vo.ArticleSaveVO;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 攻略前台接口：GET 为公开读路径；POST / PUT / DELETE 为登录档写路径（拦截器按方法分档）。
 * 后台审核接口在 {@link AdminArticleController}，「我的发布」在 {@link UserArticleController}。
 */
@RestController
@RequestMapping("/api/article")
public class ArticleController {

    private final ArticleService articleService;
    private final ArticleAuthoringService authoringService;

    public ArticleController(ArticleService articleService, ArticleAuthoringService authoringService) {
        this.articleService = articleService;
        this.authoringService = authoringService;
    }

    @GetMapping("/page")
    public Result<PageResult<ArticleCardVO>> page(ArticlePageQuery query) {
        return Result.ok(articleService.page(query));
    }

    @GetMapping("/{id}")
    public Result<ArticleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(articleService.detail(id));
    }

    @PostMapping
    public Result<ArticleSaveVO> create(@RequestBody ArticleSaveRequest request) {
        return Result.ok(authoringService.create(LoginUserContext.requireUserId(), request));
    }

    @PutMapping("/{id}")
    public Result<ArticleSaveVO> update(@PathVariable Long id, @RequestBody ArticleSaveRequest request) {
        return Result.ok(authoringService.update(LoginUserContext.requireUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        authoringService.delete(LoginUserContext.requireUserId(), id);
        return Result.ok();
    }
}
