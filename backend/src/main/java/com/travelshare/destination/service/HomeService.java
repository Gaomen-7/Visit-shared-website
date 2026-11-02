package com.travelshare.destination.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.service.ArticleService;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.carousel.mapper.CarouselMapper;
import com.travelshare.common.RedisCache;
import com.travelshare.common.RedisKeys;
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

    private static final Logger log = LoggerFactory.getLogger(HomeService.class);

    /** 热门攻略 / 最新发布两个区块的固定条数（服务端 LIMIT）。 */
    private static final int HOME_ARTICLE_LIMIT = 8;

    private static final TypeReference<List<ArticleCardVO>> HOT_LIST_TYPE = new TypeReference<>() {
    };

    private final CarouselMapper carouselMapper;
    private final DestinationMapper destinationMapper;
    private final ArticleService articleService;
    private final RedisCache redisCache;
    private final ObjectMapper objectMapper;
    private final long homeHotTtlSeconds;

    public HomeService(CarouselMapper carouselMapper, DestinationMapper destinationMapper,
                       ArticleService articleService, RedisCache redisCache, ObjectMapper objectMapper,
                       @Value("${app.cache.home-hot-ttl-seconds:300}") long homeHotTtlSeconds) {
        this.carouselMapper = carouselMapper;
        this.destinationMapper = destinationMapper;
        this.articleService = articleService;
        this.redisCache = redisCache;
        this.objectMapper = objectMapper;
        this.homeHotTtlSeconds = homeHotTtlSeconds;
    }

    public List<HomeCarouselVO> listCarousels() {
        return carouselMapper.selectHomeList();
    }

    /**
     * 首页热门攻略：先查缓存，未命中走既有聚合查询并回填（FR-CACHE-01，键 home:hot，TTL 5 分钟）。
     *
     * <p>只缓存这一个区块——轮播 / 最新发布 / 热门目的地保持实时取数。取数口径完全复用
     * {@link ArticleService} 的可见性片段与最热公式，缓存层不内联第二份条件。
     * Redis 不可用时 {@link RedisCache} 返回 null，直接回源，接口行为与不装 Redis 一致。
     */
    public List<ArticleCardVO> listHotArticles() {
        List<ArticleCardVO> cached = readHotCache();
        if (cached != null) {
            return cached;
        }
        List<ArticleCardVO> articles = listArticlesBySort("hot");
        writeHotCache(articles);
        return articles;
    }

    /** 缓存未命中、内容不可解析与 Redis 降级都返回 null，统一走回源。 */
    private List<ArticleCardVO> readHotCache() {
        String cached = redisCache.get(RedisKeys.HOME_HOT);
        if (cached == null) {
            return null;
        }
        try {
            return objectMapper.readValue(cached, HOT_LIST_TYPE);
        } catch (JsonProcessingException e) {
            log.warn("首页热门缓存不可解析，按未命中处理：{}", e.getMessage());
            return null;
        }
    }

    private void writeHotCache(List<ArticleCardVO> articles) {
        try {
            redisCache.set(RedisKeys.HOME_HOT, objectMapper.writeValueAsString(articles), homeHotTtlSeconds);
        } catch (JsonProcessingException e) {
            log.warn("首页热门缓存序列化失败，跳过回填：{}", e.getMessage());
        }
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
