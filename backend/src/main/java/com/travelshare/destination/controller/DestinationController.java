package com.travelshare.destination.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.service.ArticleReadService;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.destination.service.DestinationService;
import com.travelshare.destination.vo.DestinationDetailVO;
import com.travelshare.destination.vo.DestinationOptionVO;

/** 前台目的地只读接口（公开档，方案 §8.4）。 */
@RestController
@RequestMapping("/api/destination")
public class DestinationController {

    private final DestinationService destinationService;
    private final ArticleReadService articleReadService;

    public DestinationController(DestinationService destinationService, ArticleReadService articleReadService) {
        this.destinationService = destinationService;
        this.articleReadService = articleReadService;
    }

    @GetMapping("/list")
    public Result<List<DestinationOptionVO>> list() {
        return Result.ok(destinationService.listOptions());
    }

    @GetMapping("/{id}")
    public Result<DestinationDetailVO> detail(@PathVariable Long id) {
        return Result.ok(destinationService.detail(id));
    }

    /** 目的地聚合页攻略分页（FR-DST-01）：目的地不存在或已逻辑删 404；仅返回该目的地前台可见攻略。 */
    @GetMapping("/{id}/article/page")
    public Result<PageResult<ArticleCardVO>> articlePage(
            @PathVariable Long id,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String sort) {
        return Result.ok(articleReadService.pageByDestination(id, pageNum, pageSize, sort));
    }
}