package com.travelshare.article.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.article.dto.ArticleQuery;
import com.travelshare.article.dto.ArticleTagRow;
import com.travelshare.article.enums.ArticleStatus;
import com.travelshare.article.mapper.ArticleReadMapper;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.article.vo.ArticleListVO;
import com.travelshare.article.vo.ArticleTagVO;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.common.BizException;
import com.travelshare.common.LoginUser;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.mapper.DestinationMapper;

/**
 * 攻略读侧业务（FR-ART-02 / FR-ART-03 / FR-ART-04、FR-DST-01 聚合页取数）。
 *
 * <p>可见性：列表 / 本文聚合页仅见 status=2 且 deleted=0（Mapper SQL 硬编码）。
 * 详情分流（GDD §0.6 / FR-ART-04）：
 * <ul>
 *   <li>通过态 → 公开读，原子自增浏览量并返回库内最新值；</li>
 *   <li>非通过态 → 仅作者本人可预览（200，不计浏览量）；其余一律 404「内容不存在或不可见」；</li>
 *   <li>不存在或已逻辑删除 → 404。</li>
 * </ul>
 */
@Service
public class ArticleReadService {

    public static final String SORT_LATEST = "latest";
    public static final String SORT_HOT = "hot";

    private static final int MAX_KEYWORD_LENGTH = 50;
    private static final String NOT_VISIBLE_MESSAGE = "内容不存在或不可见";
    private static final String INVALID_SORT_MESSAGE = "排序参数不合法，仅支持 latest / hot";

    private final ArticleReadMapper articleReadMapper;
    private final DestinationMapper destinationMapper;
    private final CacheService cacheService;

    public ArticleReadService(ArticleReadMapper articleReadMapper, DestinationMapper destinationMapper,
            CacheService cacheService) {
        this.articleReadMapper = articleReadMapper;
        this.destinationMapper = destinationMapper;
        this.cacheService = cacheService;
    }

    /**
     * 攻略列表（FR-ART-02 / FR-ART-03）：关键词只匹配 title + content_text，不触碰富文本 content；
     * 目的地 / 标签（单选）/ 花费区间可组合；sort 缺省 latest，非法值 400。
     */
    public PageResult<ArticleListVO> page(Integer pageNum, Integer pageSize, String sort, String keyword,
            Long destinationId, Long tagId, Integer minCost, Integer maxCost) {
        boolean hot = resolveHot(sort);
        if (minCost != null && maxCost != null && minCost > maxCost) {
            throw new BizException(400, "最低花费不能大于最高花费");
        }
        ArticleQuery query = new ArticleQuery();
        query.setDestinationId(destinationId);
        query.setTagId(tagId);
        query.setKeywordLike(normalizeKeywordLike(keyword));
        query.setMinCost(minCost);
        query.setMaxCost(maxCost);
        query.setHot(hot);

        Page<ArticleListVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<ArticleListVO> result = articleReadMapper.selectVisiblePage(page, query);
        attachTags(result.getRecords());
        return PageResult.of(result);
    }

    /** 目的地聚合页攻略分页（FR-DST-01）：目的地不存在或已逻辑删 404；无可见攻略返回 200 空页。 */
    public PageResult<ArticleCardVO> pageByDestination(Long destinationId, Integer pageNum, Integer pageSize,
            String sort) {
        boolean hot = resolveHot(sort);
        Destination destination = destinationId == null ? null : destinationMapper.selectById(destinationId);
        if (destination == null) {
            throw new BizException(404, "目的地不存在");
        }
        Page<ArticleCardVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<ArticleCardVO> result = articleReadMapper.selectVisibleCardPage(page, destinationId, hot);
        return PageResult.of(result);
    }

    /** 攻略详情（FR-ART-04）：通过态累加浏览量；作者预览非通过态不计浏览量；其余 404。 */
    public ArticleDetailVO detail(Long id) {
        ArticleDetailVO detail = id == null ? null : articleReadMapper.selectDetailById(id);
        if (detail == null) {
            throw new BizException(404, NOT_VISIBLE_MESSAGE);
        }

        LoginUser loginUser = LoginUserContext.get();
        Long currentUserId = loginUser == null ? null : loginUser.getUserId();
        boolean approved = detail.getStatus() != null && detail.getStatus() == ArticleStatus.APPROVED.getCode();

        if (approved) {
            // 原子自增后回查库内最新值，保证返回的 viewCount 与库内一致
            articleReadMapper.increaseViewCount(id);
            Integer latest = articleReadMapper.selectViewCount(id);
            if (latest != null) {
                detail.setViewCount(latest);
            }
            // P1-3：浏览量变化影响首页热门排序与看板概览，主动失效对应缓存
            cacheService.evict(CacheKeys.HOME_ARTICLE_HOT, CacheKeys.ADMIN_STATS_OVERVIEW);
        } else if (currentUserId == null || !currentUserId.equals(detail.getAuthorId())) {
            throw new BizException(404, NOT_VISIBLE_MESSAGE);
        }

        detail.setTags(loadTags(id));
        if (currentUserId != null) {
            detail.setLiked(articleReadMapper.countLikeRecord(currentUserId, id) > 0);
            detail.setCollected(articleReadMapper.countCollectRecord(currentUserId, id) > 0);
        }
        return detail;
    }

    /**
     * 作者编辑态专属详情（P1-1，登录档）：仅当前登录作者本人可读自己的全部五态攻略。
     *
     * <p>与 {@link #detail(Long)} 的区别：严格只读——不自增 view_count、不改 update_time，
     * 供编辑页回显使用；非本人 403「无权限查看该攻略」，不存在或已逻辑删除 404。
     */
    public ArticleDetailVO mineDetail(Long id) {
        Long currentUserId = LoginUserContext.requireUserId();
        ArticleDetailVO detail = id == null ? null : articleReadMapper.selectDetailById(id);
        if (detail == null) {
            throw new BizException(404, NOT_VISIBLE_MESSAGE);
        }
        if (!currentUserId.equals(detail.getAuthorId())) {
            throw new BizException(403, "无权限查看该攻略");
        }
        detail.setTags(loadTags(id));
        detail.setLiked(articleReadMapper.countLikeRecord(currentUserId, id) > 0);
        detail.setCollected(articleReadMapper.countCollectRecord(currentUserId, id) > 0);
        return detail;
    }

    private boolean resolveHot(String sort) {
        if (!StringUtils.hasText(sort) || SORT_LATEST.equals(sort.trim())) {
            return false;
        }
        if (SORT_HOT.equals(sort.trim())) {
            return true;
        }
        throw new BizException(400, INVALID_SORT_MESSAGE);
    }

    /** 关键词 trim 后为空视为无条件；超 50 截断不报错（GDD FR-ART-03）；转义 LIKE 通配符。 */
    private String normalizeKeywordLike(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            trimmed = trimmed.substring(0, MAX_KEYWORD_LENGTH);
        }
        return trimmed.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private void attachTags(List<ArticleListVO> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(records.size());
        for (ArticleListVO record : records) {
            ids.add(record.getId());
        }
        Map<Long, List<ArticleTagVO>> grouped = groupTags(articleReadMapper.selectActiveTagsByArticleIds(ids));
        for (ArticleListVO record : records) {
            record.setTags(grouped.getOrDefault(record.getId(), Collections.emptyList()));
        }
    }

    private List<ArticleTagVO> loadTags(Long articleId) {
        List<ArticleTagRow> rows = articleReadMapper.selectActiveTagsByArticleIds(Collections.singletonList(articleId));
        List<ArticleTagVO> tags = new ArrayList<>(rows.size());
        for (ArticleTagRow row : rows) {
            tags.add(new ArticleTagVO(row.getId(), row.getName()));
        }
        return tags;
    }

    private Map<Long, List<ArticleTagVO>> groupTags(List<ArticleTagRow> rows) {
        Map<Long, List<ArticleTagVO>> grouped = new HashMap<>();
        for (ArticleTagRow row : rows) {
            grouped.computeIfAbsent(row.getArticleId(), key -> new ArrayList<>())
                    .add(new ArticleTagVO(row.getId(), row.getName()));
        }
        return grouped;
    }
}