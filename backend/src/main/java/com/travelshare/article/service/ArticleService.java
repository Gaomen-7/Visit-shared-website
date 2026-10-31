package com.travelshare.article.service;

import java.util.Collections;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.account.entity.User;
import com.travelshare.account.mapper.UserMapper;
import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.common.BizException;
import com.travelshare.common.LoginUser;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.mapper.DestinationMapper;
import com.travelshare.interact.service.ViewerFlagsService;
import com.travelshare.tag.mapper.TagMapper;

/**
 * 攻略只读路径：列表分页与详情。
 *
 * <p>可见性判断统一走 {@link ArticleVisibility}；本类不内联第二份 {@code status=2 AND deleted=0}。
 */
@Service
public class ArticleService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_KEYWORD_LENGTH = 50;

    private final ArticleMapper articleMapper;
    private final UserMapper userMapper;
    private final DestinationMapper destinationMapper;
    private final TagMapper tagMapper;
    private final ViewerFlagsService viewerFlagsService;

    public ArticleService(ArticleMapper articleMapper, UserMapper userMapper,
                          DestinationMapper destinationMapper, TagMapper tagMapper,
                          ViewerFlagsService viewerFlagsService) {
        this.articleMapper = articleMapper;
        this.userMapper = userMapper;
        this.destinationMapper = destinationMapper;
        this.tagMapper = tagMapper;
        this.viewerFlagsService = viewerFlagsService;
    }

    public PageResult<ArticleCardVO> page(ArticlePageQuery query) {
        normalize(query);
        IPage<ArticleCardVO> result = articleMapper.selectCardPage(
                new Page<>(query.getPageNum(), query.getPageSize()),
                query, ArticleVisibility.APPROVED);
        return PageResult.of(result);
    }

    /**
     * 详情三分（GDD §0.6 / FR-ART-04）：
     * 前台可见 → 完整详情且浏览量 +1；作者本人非通过 → 预览视图且不计数；
     * 其余一切情形 → 统一「内容不存在或不可见」，不区分具体原因。
     */
    public ArticleDetailVO detail(Long id) {
        // 前台可见走与列表同一份 frontVisible 条件；命中即公开详情，浏览量 +1。
        Article visible = articleMapper.selectVisibleById(id, ArticleVisibility.APPROVED);
        if (visible != null) {
            articleMapper.incrementViewCount(id);
            visible.setViewCount(visible.getViewCount() + 1);
            ArticleDetailVO vo = toDetail(visible, false, false);
            fillViewerFlags(vo, id);
            return vo;
        }

        // 未命中外台可见条件：只有作者本人能看到预览视图（逻辑删由 @TableLogic 过滤，作者也不可见）。
        Article article = articleMapper.selectById(id);
        if (article == null) {
            throw invisible();
        }
        LoginUser loginUser = LoginUserContext.get();
        if (loginUser == null || !article.getUserId().equals(loginUser.getUserId())) {
            throw invisible();
        }
        return toDetail(article, true, true);
    }

    /**
     * 后台读路径：非删除任意态可看完整内容 + 状态 + 理由留痕，且不计浏览量。
     * 浏览量只随前台可见读路径 +1，管理端查看不制造虚假热度。
     */
    public ArticleDetailVO manageDetail(Long id) {
        Article article = articleMapper.selectById(id);
        if (article == null) {
            throw invisible();
        }
        return toDetail(article, false, true);
    }

    private ArticleDetailVO toDetail(Article article, boolean preview, boolean includeReason) {
        ArticleDetailVO vo = new ArticleDetailVO();
        vo.setId(article.getId());
        vo.setTitle(article.getTitle());
        vo.setContent(article.getContent());
        vo.setCoverImg(article.getCoverImg());
        vo.setDays(article.getDays());
        vo.setCost(article.getCost());
        vo.setViewCount(article.getViewCount());
        vo.setLikeCount(article.getLikeCount());
        vo.setCollectCount(article.getCollectCount());
        vo.setCommentCount(article.getCommentCount());
        vo.setCreateTime(article.getCreateTime());
        vo.setStatus(article.getStatus());
        vo.setPreview(preview);
        // 互动标记默认 false：前端只看布尔，预览 / 后台 / 游客路径一律不能留 null。
        vo.setLiked(false);
        vo.setCollected(false);
        // 公开详情不带出旧治理理由；作者预览与后台管理视图都保留理由留痕。
        vo.setRejectReason(includeReason ? article.getRejectReason() : null);
        vo.setAuthorId(article.getUserId());

        User author = userMapper.selectById(article.getUserId());
        if (author != null) {
            vo.setAuthorNickname(author.getNickname());
            vo.setAuthorAvatar(author.getAvatar());
        }

        if (article.getDestinationId() != null) {
            Destination destination = destinationMapper.selectById(article.getDestinationId());
            if (destination != null) {
                vo.setDestinationId(destination.getId());
                vo.setDestinationName(destination.getName());
            }
        }

        vo.setTags(tagMapper.selectByArticleId(article.getId()));
        if (vo.getTags() == null) {
            vo.setTags(Collections.emptyList());
        }
        return vo;
    }

    /**
     * 详情页互动状态（方案 §8.2：不新增独立「是否已赞」端点）：
     * 有效 Token 时由 interact 侧的 {@link ViewerFlagsService} 判断是否已赞/已收藏，
     * 游客与无效 Token 保持 {@code false}。攻略读路径只依赖该服务边界，不反向 import 互动侧数据层。
     */
    private void fillViewerFlags(ArticleDetailVO vo, Long articleId) {
        LoginUser loginUser = LoginUserContext.get();
        if (loginUser == null) {
            return;
        }
        Long userId = loginUser.getUserId();
        vo.setLiked(viewerFlagsService.liked(userId, articleId));
        vo.setCollected(viewerFlagsService.collected(userId, articleId));
    }

    private BizException invisible() {
        return new BizException(404, ArticleVisibility.INVISIBLE_MESSAGE);
    }

    private void normalize(ArticlePageQuery query) {
        if (query.getPageNum() == null) {
            query.setPageNum(1);
        }
        if (query.getPageSize() == null) {
            query.setPageSize(DEFAULT_PAGE_SIZE);
        }
        if (query.getPageNum() < 1) {
            throw new BizException(400, "pageNum 必须大于等于 1");
        }
        if (query.getPageSize() < 1) {
            throw new BizException(400, "pageSize 必须大于等于 1");
        }
        if (query.getPageSize() > MAX_PAGE_SIZE) {
            query.setPageSize(MAX_PAGE_SIZE);
        }

        String sort = query.getSort() == null ? "" : query.getSort().trim();
        if (sort.isEmpty()) {
            sort = "latest";
        } else if (!"latest".equals(sort) && !"hot".equals(sort)) {
            throw new BizException(400, "sort 只支持 latest 或 hot");
        }
        query.setSort(sort);

        String keyword = query.getKeyword();
        if (keyword == null || keyword.trim().isEmpty()) {
            query.setKeyword(null);
        } else {
            String trimmed = keyword.trim();
            // 超长关键词截断而不是报错（GDD FR-ART-03）。
            query.setKeyword(trimmed.length() > MAX_KEYWORD_LENGTH
                    ? trimmed.substring(0, MAX_KEYWORD_LENGTH)
                    : trimmed);
        }

        if (query.getCostMin() != null && query.getCostMax() != null
                && query.getCostMin() > query.getCostMax()) {
            throw new BizException(400, "花费区间不合法：下限不能大于上限");
        }
    }
}
