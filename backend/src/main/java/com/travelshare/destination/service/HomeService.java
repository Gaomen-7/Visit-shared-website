package com.travelshare.destination.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.service.ArticleService;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.carousel.mapper.CarouselMapper;
import com.travelshare.destination.mapper.DestinationMapper;
import com.travelshare.destination.vo.HomeCarouselVO;
import com.travelshare.destination.vo.HomeDestinationVO;

/**
 * 首页四区块取数（H2，公开档）。口径回引 spec 实现定案 #11：
 *
 * <ul>
 *   <li>轮播：启用未删项按 sort ASC（条数由后台控制，不设上限）。</li>
 *   <li>热门攻略 / 最新发布：固定 8 条，直接复用前台攻略列表读路径
 *       （可见性片段、最热公式与最新破缺口径都不在这里写第二份），分页取第一页 8 条即 LIMIT 8。</li>
 *   <li>热门目的地：前台可见攻略数 DESC、并列 id ASC 取前 6 个（0 篇不排除、排尾部，不足 6 个返回实际条数）。</li>
 * </ul>
 */
@Service
public class HomeService {

    /** 热门攻略 / 最新发布两个区块的固定条数（服务端 LIMIT）。 */
    private static final int HOME_ARTICLE_LIMIT = 8;

    private final CarouselMapper carouselMapper;
    private final DestinationMapper destinationMapper;
    private final ArticleService articleService;

    public HomeService(CarouselMapper carouselMapper, DestinationMapper destinationMapper,
                       ArticleService articleService) {
        this.carouselMapper = carouselMapper;
        this.destinationMapper = destinationMapper;
        this.articleService = articleService;
    }

    public List<HomeCarouselVO> listCarousels() {
        return carouselMapper.selectHomeList();
    }

    public List<ArticleCardVO> listHotArticles() {
        return listArticlesBySort("hot");
    }

    public List<ArticleCardVO> listLatestArticles() {
        return listArticlesBySort("latest");
    }

    public List<HomeDestinationVO> listHotDestinations() {
        return destinationMapper.selectHotDestinations(ArticleVisibility.APPROVED);
    }

    /**
     * 复用攻略列表读路径：把分页大小固定为 8、排序值交给既有归一化，
     * 可见性条件（status=通过 且 deleted=0）由 {@link ArticleService} 的同一份片段保证。
     */
    private List<ArticleCardVO> listArticlesBySort(String sort) {
        ArticlePageQuery query = new ArticlePageQuery();
        query.setPageNum(1);
        query.setPageSize(HOME_ARTICLE_LIMIT);
        query.setSort(sort);
        return articleService.page(query).getRecords();
    }
}
