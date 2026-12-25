package com.travelshare.interact.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.travelshare.article.entity.Article;
import com.travelshare.article.enums.ArticleStatus;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.common.BizException;
import com.travelshare.interact.dto.ArticleCounts;
import com.travelshare.interact.mapper.CollectRecordMapper;
import com.travelshare.interact.mapper.InteractionCounterMapper;
import com.travelshare.interact.mapper.LikeRecordMapper;
import com.travelshare.interact.vo.CollectStateVO;
import com.travelshare.interact.vo.LikeStateVO;

/**
 * 点赞 / 收藏业务（FR-ACT-01 / FR-ACT-02）。
 *
 * <p>统一前置（GDD §3）：互动对象必须前台可见（status=2 AND deleted=0），否则 400「内容不存在或不可见」。
 * 点赞 / 收藏 / 取消在同一事务内完成「记录表写入或物理删除 + article 计数原子增减」；
 * 重复点赞 / 收藏由 uk_user_article 唯一索引兜底（DuplicateKeyException → 400），绝不重复累加计数；
 * 取消时物理删除 affected == 0 → 400，绝不扣减计数。
 */
@Service
public class InteractionService {

    private static final String NOT_VISIBLE_MESSAGE = "内容不存在或不可见";

    private final ArticleMapper articleMapper;
    private final LikeRecordMapper likeRecordMapper;
    private final CollectRecordMapper collectRecordMapper;
    private final InteractionCounterMapper counterMapper;
    private final CacheService cacheService;

    public InteractionService(ArticleMapper articleMapper, LikeRecordMapper likeRecordMapper,
            CollectRecordMapper collectRecordMapper, InteractionCounterMapper counterMapper,
            CacheService cacheService) {
        this.articleMapper = articleMapper;
        this.likeRecordMapper = likeRecordMapper;
        this.collectRecordMapper = collectRecordMapper;
        this.counterMapper = counterMapper;
        this.cacheService = cacheService;
    }

    /** 点赞 / 收藏计数变化影响首页热门排序与看板概览，提交后主动失效对应缓存（P1-3）。 */
    private void evictInteractionRelatedCaches() {
        cacheService.evictAfterCommit(CacheKeys.HOME_ARTICLE_HOT, CacheKeys.ADMIN_STATS_OVERVIEW);
    }

    @Transactional
    public LikeStateVO like(Long userId, Long articleId) {
        requireVisibleArticle(articleId);
        try {
            likeRecordMapper.insert(userId, articleId);
        } catch (DuplicateKeyException e) {
            throw new BizException(400, "您已点赞过该攻略");
        }
        if (counterMapper.increaseLikeCount(articleId) == 0) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }
        ArticleCounts counts = counterMapper.selectCounts(articleId);
        evictInteractionRelatedCaches();
        return new LikeStateVO(articleId, true, counts.getLikeCount());
    }

    @Transactional
    public LikeStateVO cancelLike(Long userId, Long articleId) {
        requireVisibleArticle(articleId);
        if (likeRecordMapper.delete(userId, articleId) == 0) {
            throw new BizException(400, "尚未点赞该攻略");
        }
        if (counterMapper.decreaseLikeCount(articleId) == 0) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }
        ArticleCounts counts = counterMapper.selectCounts(articleId);
        evictInteractionRelatedCaches();
        return new LikeStateVO(articleId, false, counts.getLikeCount());
    }

    @Transactional
    public CollectStateVO collect(Long userId, Long articleId) {
        requireVisibleArticle(articleId);
        try {
            collectRecordMapper.insert(userId, articleId);
        } catch (DuplicateKeyException e) {
            throw new BizException(400, "您已收藏过该攻略");
        }
        if (counterMapper.increaseCollectCount(articleId) == 0) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }
        ArticleCounts counts = counterMapper.selectCounts(articleId);
        evictInteractionRelatedCaches();
        return new CollectStateVO(articleId, true, counts.getCollectCount());
    }

    @Transactional
    public CollectStateVO cancelCollect(Long userId, Long articleId) {
        requireVisibleArticle(articleId);
        if (collectRecordMapper.delete(userId, articleId) == 0) {
            throw new BizException(400, "尚未收藏该攻略");
        }
        if (counterMapper.decreaseCollectCount(articleId) == 0) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }
        ArticleCounts counts = counterMapper.selectCounts(articleId);
        evictInteractionRelatedCaches();
        return new CollectStateVO(articleId, false, counts.getCollectCount());
    }

    /** 统一前置（GDD §3）：目标攻略必须存在且前台可见（status=2 AND deleted=0），否则 400 业务错误。 */
    private void requireVisibleArticle(Long articleId) {
        Article article = articleId == null ? null : articleMapper.selectById(articleId);
        if (article == null || article.getStatus() == null
                || article.getStatus() != ArticleStatus.APPROVED.getCode()) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }
    }
}