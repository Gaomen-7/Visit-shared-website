package com.travelshare.destination.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.common.Result;
import com.travelshare.destination.service.HomeService;
import com.travelshare.destination.vo.HotDestinationVO;

/** 首页剩余三区块只读接口（公开档，方案 §8.4；/api/home/carousel 已在 T1 由 carousel 模块实现）。 */
@RestController
@RequestMapping("/api/home")
public class HomeController {

    private final HomeService homeService;

    public HomeController(HomeService homeService) {
        this.homeService = homeService;
    }

    @GetMapping("/article/hot")
    public Result<List<ArticleCardVO>> hotArticles() {
        return Result.ok(homeService.hotArticles());
    }

    @GetMapping("/article/latest")
    public Result<List<ArticleCardVO>> latestArticles() {
        return Result.ok(homeService.latestArticles());
    }

    @GetMapping("/destination/hot")
    public Result<List<HotDestinationVO>> hotDestinations() {
        return Result.ok(homeService.hotDestinations());
    }
}