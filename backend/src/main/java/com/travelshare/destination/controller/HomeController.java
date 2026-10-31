package com.travelshare.destination.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.common.Result;
import com.travelshare.destination.service.HomeService;
import com.travelshare.destination.vo.HomeCarouselVO;
import com.travelshare.destination.vo.HomeDestinationVO;

/**
 * 首页四区块取数（H2，公开档）：轮播、热门攻略 8、最新发布 8、热门目的地 6。
 *
 * <p>四条均为只读取数，无参数；前缀 {@code /api/home} 已在截获器的公开白名单内。
 * 卡片形态复用前台列表 {@link ArticleCardVO}，不另造首页专用卡片。
 */
@RestController
@RequestMapping("/api/home")
public class HomeController {

    private final HomeService homeService;

    public HomeController(HomeService homeService) {
        this.homeService = homeService;
    }

    @GetMapping("/carousel")
    public Result<List<HomeCarouselVO>> carousels() {
        return Result.ok(homeService.listCarousels());
    }

    @GetMapping("/article/hot")
    public Result<List<ArticleCardVO>> hotArticles() {
        return Result.ok(homeService.listHotArticles());
    }

    @GetMapping("/article/latest")
    public Result<List<ArticleCardVO>> latestArticles() {
        return Result.ok(homeService.listLatestArticles());
    }

    @GetMapping("/destination/hot")
    public Result<List<HomeDestinationVO>> hotDestinations() {
        return Result.ok(homeService.listHotDestinations());
    }
}
