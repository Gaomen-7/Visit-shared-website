package com.travelshare.admin.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.admin.dto.AdminCommentPageQuery;
import com.travelshare.admin.vo.AdminCommentCardVO;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.interact.entity.Comment;
import com.travelshare.interact.mapper.CommentMapper;

/**
 * 后台评论治理（AD2，spec 实现定案 #5）：分页巡查、所属攻略定位、删除违规评论。
 *
 * <p>口径：
 * <ul>
 *   <li>后台全集：列表含已逻辑删除的评论与挂在已逻辑删除攻略下的评论，均带标注供溯源。</li>
 *   <li>删除走逻辑删（行留库），条件更新 {@code WHERE deleted = 0}；affected 0 行（含重复删除）
 *       返回业务错误，与审核乐观锁守卫同款口径。</li>
 *   <li>恒等可见评论数：删除与 {@code article.comment_count} −1 在同一事务内完成，
 *       与作者自删同规则。</li>
 * </ul>
 */
@Service
public class AdminCommentService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final CommentMapper commentMapper;
    private final ArticleMapper articleMapper;

    public AdminCommentService(CommentMapper commentMapper, ArticleMapper articleMapper) {
        this.commentMapper = commentMapper;
        this.articleMapper = articleMapper;
    }

    public PageResult<AdminCommentCardVO> page(AdminCommentPageQuery query) {
        normalize(query);
        return PageResult.of(commentMapper.selectAdminPage(
                new Page<>(query.getPageNum(), query.getPageSize()), query.getKeyword()));
    }

    /** 删除违规评论：逻辑删 + 所属攻略评论数 −1 同事务；已删 / 不存在一律业务错误。 */
    @Transactional
    public void delete(Long id) {
        // selectById 走逻辑删过滤：已删评论在这里即视为不存在，避免重复删除制造计数错减。
        Comment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw new BizException(400, "评论不存在或已删除");
        }
        if (commentMapper.deleteById(id) == 0) {
            throw new BizException(400, "评论不存在或已删除");
        }
        articleMapper.incrementCommentCount(comment.getArticleId(), -1);
    }

    private void normalize(AdminCommentPageQuery query) {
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
        query.setKeyword(trimToNull(query.getKeyword()));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
