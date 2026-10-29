package com.travelshare.article.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.service.ArticleService;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 攻略读接口（公开档）：列表分页与详情。写路径归 article-authoring 模块，本模块不提供。
 */
@RestController
@RequestMapping("/api/article")
public class ArticleController {

    private final ArticleService articleService;

    public ArticleController(ArticleService articleService) {
        this.articleService = articleService;
    }

    @GetMapping("/page")
    public Result<PageResult<ArticleCardVO>> page(ArticlePageQuery query) {
        return Result.ok(articleService.page(query));
    }

    @GetMapping("/{id}")
    public Result<ArticleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(articleService.detail(id));
    }
}
