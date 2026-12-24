package com.travelshare.interact.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.account.entity.User;
import com.travelshare.account.mapper.UserMapper;
import com.travelshare.article.entity.Article;
import com.travelshare.article.enums.ArticleStatus;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.interact.dto.CommentCreateRequest;
import com.travelshare.interact.entity.Comment;
import com.travelshare.interact.mapper.CommentMapper;
import com.travelshare.interact.mapper.InteractionCounterMapper;
import com.travelshare.interact.vo.CommentVO;

/**
 * 一级评论业务（FR-ACT-03 发表 / FR-ACT-04 删除本人评论）。
 *
 * <p>P0 只支持一级评论：parent_id 恒写 null（HLD §3.2 剪裁 1）。
 * 发表：单事务内插 comment + article.comment_count 原子 +1；
 * 删除：条件逻辑删除（id + user_id + deleted=0）affected == 1 才原子 -1，保证并发双删不重复扣减、
 * comment_count 恒等可见评论数（GDD FR-ACT-04 / FR-ADMIN-COMMENT-01）。
 */
@Service
public class CommentService {

    private static final int MAX_CONTENT_LENGTH = 500;
    private static final String NOT_VISIBLE_MESSAGE = "内容不存在或不可见";
    private static final String NOT_FOUND_MESSAGE = "评论不存在";

    private final ArticleMapper articleMapper;
    private final CommentMapper commentMapper;
    private final InteractionCounterMapper counterMapper;
    private final UserMapper userMapper;

    public CommentService(ArticleMapper articleMapper, CommentMapper commentMapper,
            InteractionCounterMapper counterMapper, UserMapper userMapper) {
        this.articleMapper = articleMapper;
        this.commentMapper = commentMapper;
        this.counterMapper = counterMapper;
        this.userMapper = userMapper;
    }

    @Transactional
    public CommentVO create(Long userId, CommentCreateRequest request) {
        String content = normalizeContent(request == null ? null : request.getContent());
        Long articleId = request == null ? null : request.getArticleId();
        requireVisibleArticle(articleId);

        Comment comment = new Comment();
        comment.setArticleId(articleId);
        comment.setUserId(userId);
        comment.setContent(content);
        comment.setParentId(null);
        comment.setDeleted(0);
        commentMapper.insert(comment);

        if (counterMapper.increaseCommentCount(articleId) == 0) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }

        User author = userMapper.selectById(userId);
        return new CommentVO(comment.getId(), articleId, userId,
                author == null ? null : author.getNickname(), author == null ? null : author.getAvatar(),
                content, comment.getCreateTime());
    }

    @Transactional
    public void delete(Long userId, Long commentId) {
        Comment comment = commentId == null ? null : commentMapper.selectById(commentId);
        if (comment == null) {
            throw new BizException(404, NOT_FOUND_MESSAGE);
        }
        if (!comment.getUserId().equals(userId)) {
            throw new BizException(403, "无权删除他人评论");
        }
        if (commentMapper.logicDeleteByIdAndUser(commentId, userId) == 0) {
            // 并发双删：另一请求已置 deleted=1，本请求整体回滚、不重复扣减
            throw new BizException(404, NOT_FOUND_MESSAGE);
        }
        counterMapper.decreaseCommentCount(comment.getArticleId());
    }

    /** 公开评论分页（FR-ACT-03）：攻略不可见 / 已删 / 不存在 404；仅未删评论，create_time 正序。 */
    public PageResult<CommentVO> page(Long articleId, Integer pageNum, Integer pageSize) {
        if (articleId == null) {
            throw new BizException(400, "缺少攻略 id 参数");
        }
        Article article = articleMapper.selectById(articleId);
        if (article == null || article.getStatus() == null
                || article.getStatus() != ArticleStatus.APPROVED.getCode()) {
            throw new BizException(404, NOT_VISIBLE_MESSAGE);
        }
        Page<CommentVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<CommentVO> result = commentMapper.selectVisiblePage(page, articleId);
        return PageResult.of(result);
    }

    /** 内容 trim 后 1–500 字符（按 Unicode 码点计，emoji 计 1 个字符）；纯空白 / 超长 → 400。 */
    private String normalizeContent(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        int length = trimmed.codePointCount(0, trimmed.length());
        if (length < 1 || length > MAX_CONTENT_LENGTH) {
            throw new BizException(400, "评论内容需为 1-500 个字符");
        }
        return trimmed;
    }

    private void requireVisibleArticle(Long articleId) {
        Article article = articleId == null ? null : articleMapper.selectById(articleId);
        if (article == null || article.getStatus() == null
                || article.getStatus() != ArticleStatus.APPROVED.getCode()) {
            throw new BizException(400, NOT_VISIBLE_MESSAGE);
        }
    }
}