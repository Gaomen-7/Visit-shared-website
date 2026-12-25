package com.travelshare.destination.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.travelshare.article.mapper.ArticleReadMapper;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.destination.vo.HotDestinationVO;

/** 首页剩余三区块取数（FR-HOME-01 / 方案 §8.4；轮播由 carousel 模块的 /api/home/carousel 提供）。 */
@Service
public class HomeService {

    /** 热门攻略 / 最新发布各固定 8 条（FR-HOME-01）。 */
    public static final int HOME_ARTICLE_LIMIT = 8;
    /** 热门目的地固定 6 个（FR-HOME-01）。 */
    public static final int HOME_DESTINATION_LIMIT = 6;

    private final ArticleReadMapper articleReadMapper;
    private final CacheService cacheService;

    public HomeService(ArticleReadMapper articleReadMapper, CacheService cacheService) {
        this.articleReadMapper = articleReadMapper;
        this.cacheService = cacheService;
    }

    /** 热门攻略 8 条：最热公式排序，仅前台可见攻略。P1-3：热点缓存（key=home:article:hot）。 */
    public List<ArticleCardVO> hotArticles() {
        return cacheService.getOrLoad(CacheKeys.HOME_ARTICLE_HOT, new TypeReference<List<ArticleCardVO>>() {
        }, () -> articleReadMapper.selectHomeCards(true, HOME_ARTICLE_LIMIT));
    }

    /** 最新发布 8 条：create_time DESC 并列 id DESC，仅前台可见攻略。P1-3：热点缓存（key=home:article:latest）。 */
    public List<ArticleCardVO> latestArticles() {
        return cacheService.getOrLoad(CacheKeys.HOME_ARTICLE_LATEST, new TypeReference<List<ArticleCardVO>>() {
        }, () -> articleReadMapper.selectHomeCards(false, HOME_ARTICLE_LIMIT));
    }

    /** 热门目的地 6 个：前台可见攻略数 DESC 并列 id ASC，0 篇不排除。P1-3：热点缓存（key=home:destination:hot）。 */
    public List<HotDestinationVO> hotDestinations() {
        return cacheService.getOrLoad(CacheKeys.HOME_DESTINATION_HOT, new TypeReference<List<HotDestinationVO>>() {
        }, () -> articleReadMapper.selectHotDestinations(HOME_DESTINATION_LIMIT));
    }
}