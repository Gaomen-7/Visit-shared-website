package com.travelshare.interact.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.account.entity.User;
import com.travelshare.account.mapper.UserMapper;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.interact.dto.CommentCreateRequest;
import com.travelshare.interact.dto.CommentPageQuery;
import com.travelshare.interact.entity.Comment;
import com.travelshare.interact.mapper.CommentMapper;
import com.travelshare.interact.vo.CommentVO;

/**
 * 一级评论闭环：发表 / 正序分页列表 / 作者自删。
 *
 * <p>三条规则口径：
 * <ul>
 *   <li>内容 trim 后 1–500 字符（纯空格与超长一律 400）；纯文本存储，不经 jsoup（白名单只用于富文本正文）。</li>
 *   <li>发表前置：目标攻略必须前台可见——可见条件复用 {@link ArticleVisibility#APPROVED}
 *       与 {@code ArticleMapper.selectVisibleById}，不内联第二份 {@code status=2 AND deleted=0}。</li>
 *   <li>自删只判归属（本人），不叠加攻略可见性前置；删他人 403，不存在 / 已删 400。</li>
 * </ul>
 *
 * <p>评论行写入（逻辑删）与 article.comment_count ±1 在同一事务内完成，计数与未删评论行恒等；
 * 计数只随评论记录增减、与攻略状态机迁移无关（GDD §0.5 计数解耦）。
 */
@Service
public class CommentService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_CONTENT_LENGTH = 500;

    private final CommentMapper commentMapper;
    private final ArticleMapper articleMapper;
    private final UserMapper userMapper;

    public CommentService(CommentMapper commentMapper, ArticleMapper articleMapper, UserMapper userMapper) {
        this.commentMapper = commentMapper;
        this.articleMapper = articleMapper;
        this.userMapper = userMapper;
    }

    /** 发表评论：只允许评论前台可见攻略；行写入与计数 +1 同事务。 */
    @Transactional
    public CommentVO create(Long userId, CommentCreateRequest request) {
        if (request.getArticleId() == null) {
            throw new BizException(400, "缺少要评论的攻略");
        }
        String content = requireContent(request.getContent());
        Article visible = articleMapper.selectVisibleById(request.getArticleId(), ArticleVisibility.APPROVED);
        if (visible == null) {
            throw new BizException(400, "只能评论前台可见的攻略");
        }

        Comment comment = new Comment();
        comment.setArticleId(visible.getId());
        comment.setUserId(userId);
        comment.setContent(content);
        // P0 恒空：二级评论是 P1 范围，parent_id 建表即含以免后续迁移。
        comment.setParentId(null);
        comment.setDeleted(0);
        commentMapper.insert(comment);
        articleMapper.incrementCommentCount(visible.getId(), 1);

        Comment saved = commentMapper.selectById(comment.getId());
        return toVO(saved, Boolean.TRUE);
    }

    /**
     * 评论列表：游客可读（读公开档）。{@code viewerId} 为 null 表示游客视角，
     * 所有条目的 {@code mine} 恒 false；带有效 Token 时逐条比对评论作者。
     *
     * <p>读路径同样受 §0.6 可见性总表约束：评论区是公开详情页的一部分，攻略本身对前台不可见时
     * （草稿 / 待审 / 驳回 / 下架 / 已逻辑删）评论也不得外泄，按详情读路径同一口径返回
     * 「内容不存在或不可见」。发表侧的前置与此同一份可见性条件。
     */
    public PageResult<CommentVO> page(CommentPageQuery query, Long viewerId) {
        if (query.getArticleId() == null) {
            throw new BizException(400, "缺少要查看的攻略");
        }
        // 参数校验先于可见性判定（与 ArticleService.normalize 同口径）：非法分页永远 400，不被 404 掩盖。
        normalize(query);
        Article visible = articleMapper.selectVisibleById(query.getArticleId(), ArticleVisibility.APPROVED);
        if (visible == null) {
            throw new BizException(404, "内容不存在或不可见");
        }
        IPage<CommentVO> result = commentMapper.selectPageByArticle(
                new Page<>(query.getPageNum(), query.getPageSize()), query.getArticleId());
        for (CommentVO vo : result.getRecords()) {
            vo.setMine(viewerId != null && viewerId.equals(vo.getUserId()));
        }
        return PageResult.of(result);
    }

    /** 作者自删：只判评论归属；逻辑删行 + comment_count −1 同事务，已删行留库供后台溯源。 */
    @Transactional
    public void delete(Long userId, Long id) {
        Comment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw new BizException(400, "评论不存在或已删除");
        }
        if (!comment.getUserId().equals(userId)) {
            throw new BizException(403, "无权限删除该评论");
        }
        if (commentMapper.deleteById(id) == 0) {
            throw new BizException(400, "评论不存在或已删除");
        }
        articleMapper.incrementCommentCount(comment.getArticleId(), -1);
    }

    private CommentVO toVO(Comment comment, Boolean mine) {
        CommentVO vo = new CommentVO();
        vo.setId(comment.getId());
        vo.setContent(comment.getContent());
        vo.setCreateTime(comment.getCreateTime());
        vo.setUserId(comment.getUserId());
        vo.setMine(mine);
        User author = userMapper.selectById(comment.getUserId());
        if (author != null) {
            vo.setAuthorNickname(author.getNickname());
            vo.setAuthorAvatar(author.getAvatar());
        }
        return vo;
    }

    /** trim 后 1–500 字符；纯空格与超长拒绝。 */
    private String requireContent(String content) {
        String trimmed = content == null ? null : content.trim();
        if (trimmed == null || trimmed.isEmpty()) {
            throw new BizException(400, "评论内容不能为空");
        }
        if (trimmed.length() > MAX_CONTENT_LENGTH) {
            throw new BizException(400, "评论内容不能超过 500 个字符");
        }
        return trimmed;
    }

    /** 分页归一化：默认 10、上限 50 截断；pageNum / pageSize < 1 直接 400（与 ArticleService 同口径）。 */
    private void normalize(CommentPageQuery query) {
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
    }
}
