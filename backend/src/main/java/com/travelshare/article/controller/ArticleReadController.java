package com.travelshare.article.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.service.ArticleReadService;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.article.vo.ArticleListVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 攻略读接口（公开档，JwtInterceptor 白名单已覆盖）：
 * 列表 / 检索 FR-ART-02 / FR-ART-03，详情 FR-ART-04。
 */
@RestController
@RequestMapping("/api/article")
public class ArticleReadController {

    private final ArticleReadService articleReadService;

    public ArticleReadController(ArticleReadService articleReadService) {
        this.articleReadService = articleReadService;
    }

    @GetMapping("/page")
    public Result<PageResult<ArticleListVO>> page(
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long destinationId,
            @RequestParam(required = false) Long tagId,
            @RequestParam(required = false) Integer minCost,
            @RequestParam(required = false) Integer maxCost) {
        return Result.ok(articleReadService.page(pageNum, pageSize, sort, keyword, destinationId, tagId,
                minCost, maxCost));
    }

    /** 详情：公开读通过态并浏览量 +1；作者本人可预览自己的非通过态攻略（不计浏览量）；其余 404。 */
    @GetMapping("/{id}")
    public Result<ArticleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(articleReadService.detail(id));
    }

    /**
     * 作者编辑态专属详情（登录档，P1-1）：仅本人可读自己的全部五态攻略，严格只读——
     * 不自增浏览量、不改 update_time；非本人 403，不存在或已删 404。
     */
    @GetMapping("/mine/{id}")
    public Result<ArticleDetailVO> mineDetail(@PathVariable Long id) {
        return Result.ok(articleReadService.mineDetail(id));
    }
}