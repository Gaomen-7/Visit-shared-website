package com.travelshare.recommend.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.Result;
import com.travelshare.recommend.service.RecommendService;

/**
 * 猜你喜欢（FR-REC-01，登录档）：首页区块独立 GET，与其余首页接口同族。
 *
 * <p>路径 {@code /api/home/article/recommend} 未被首页公开白名单逐条枚举，
 * 故默认落在登录档：游客 401（拦截器统一信封），前端游客态则不发起请求。
 * 卡片形态复用 {@link ArticleCardVO}。
 */
@RestController
@RequestMapping("/api/home/article")
public class RecommendController {

    private final RecommendService recommendService;

    public RecommendController(RecommendService recommendService) {
        this.recommendService = recommendService;
    }

    @GetMapping("/recommend")
    public Result<List<ArticleCardVO>> recommend() {
        return Result.ok(recommendService.listForUser(LoginUserContext.requireUserId()));
    }
}
