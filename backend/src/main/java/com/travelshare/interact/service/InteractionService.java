package com.travelshare.interact.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.common.BizException;
import com.travelshare.interact.entity.CollectRecord;
import com.travelshare.interact.entity.LikeRecord;
import com.travelshare.interact.mapper.CollectRecordMapper;
import com.travelshare.interact.mapper.LikeRecordMapper;
import com.travelshare.interact.vo.CountVO;

/**
 * 点赞 / 收藏写路径。
 *
 * <p>三条不变量：
 * <ul>
 *   <li>目标攻略必须前台可见（{@link ArticleMapper#selectVisibleById} + {@link ArticleVisibility#APPROVED}），
 *       非可见一律 400——互动不允许丢进前台看不到的内容里。</li>
 *   <li>防重不先查后插：直接插入，重复键异常翻译成 400；取消按 (user_id, article_id) 物理删行，
 *       影响 0 行即「未互动」。</li>
 *   <li>记录行与 {@code article} 计数列的 ±1 在同一事务内完成，计数与记录行恒等；
 *       计数只随互动记录增减，与状态机迁移无关（GDD §0.5 计数解耦）。</li>
 * </ul>
 */
@Service
public class InteractionService {

    private final ArticleMapper articleMapper;
    private final LikeRecordMapper likeRecordMapper;
    private final CollectRecordMapper collectRecordMapper;

    public InteractionService(ArticleMapper articleMapper, LikeRecordMapper likeRecordMapper,
                              CollectRecordMapper collectRecordMapper) {
        this.articleMapper = articleMapper;
        this.likeRecordMapper = likeRecordMapper;
        this.collectRecordMapper = collectRecordMapper;
    }

    @Transactional
    public CountVO like(Long userId, Long articleId) {
        requireFrontVisible(articleId);
        LikeRecord record = new LikeRecord();
        record.setUserId(userId);
        record.setArticleId(articleId);
        try {
            likeRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw new BizException(400, "已点赞");
        }
        articleMapper.incrementLikeCount(articleId, 1);
        return CountVO.ofLike(currentLikeCount(articleId));
    }

    @Transactional
    public CountVO unlike(Long userId, Long articleId) {
        requireFrontVisible(articleId);
        int deleted = likeRecordMapper.delete(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getUserId, userId)
                .eq(LikeRecord::getArticleId, articleId));
        if (deleted == 0) {
            throw new BizException(400, "未点赞");
        }
        articleMapper.incrementLikeCount(articleId, -1);
        return CountVO.ofLike(currentLikeCount(articleId));
    }

    @Transactional
    public CountVO collect(Long userId, Long articleId) {
        requireFrontVisible(articleId);
        CollectRecord record = new CollectRecord();
        record.setUserId(userId);
        record.setArticleId(articleId);
        try {
            collectRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw new BizException(400, "已收藏");
        }
        articleMapper.incrementCollectCount(articleId, 1);
        return CountVO.ofCollect(currentCollectCount(articleId));
    }

    @Transactional
    public CountVO uncollect(Long userId, Long articleId) {
        requireFrontVisible(articleId);
        int deleted = collectRecordMapper.delete(new LambdaQueryWrapper<CollectRecord>()
                .eq(CollectRecord::getUserId, userId)
                .eq(CollectRecord::getArticleId, articleId));
        if (deleted == 0) {
            throw new BizException(400, "未收藏");
        }
        articleMapper.incrementCollectCount(articleId, -1);
        return CountVO.ofCollect(currentCollectCount(articleId));
    }

    /** 互动前置：目标攻略必须前台可见（五态中只有通过且未删可见）。 */
    private void requireFrontVisible(Long articleId) {
        if (articleId == null) {
            throw new BizException(400, "内容不存在或不可见");
        }
        Article visible = articleMapper.selectVisibleById(articleId, ArticleVisibility.APPROVED);
        if (visible == null) {
            throw new BizException(400, "内容不存在或不可见");
        }
    }

    private Integer currentLikeCount(Long articleId) {
        Article article = articleMapper.selectById(articleId);
        return article == null ? null : article.getLikeCount();
    }

    private Integer currentCollectCount(Long articleId) {
        Article article = articleMapper.selectById(articleId);
        return article == null ? null : article.getCollectCount();
    }
}
