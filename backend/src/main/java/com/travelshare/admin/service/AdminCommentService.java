package com.travelshare.admin.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.admin.mapper.AdminCommentMapper;
import com.travelshare.admin.vo.AdminCommentVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.interact.entity.Comment;
import com.travelshare.interact.mapper.CommentMapper;
import com.travelshare.interact.mapper.InteractionCounterMapper;

/**
 * 后台评论治理（FR-ADMIN-COMMENT-01）。
 *
 * <p>强制删除：单事务内条件逻辑删除（不限本人，仅 deleted = 0 行）→ affected == 1 才原子扣减
 * 所属攻略 comment_count，保证「恒等可见评论数」且并发重复删除不双扣。
 * 计数扣减不限定攻略状态（InteractionCounterMapper.decreaseCommentCount 不带 status 条件），
 * 因此已下架 / 驳回 / 已删攻略下的历史违规评论同样能准确同步计数。
 */
@Service
public class AdminCommentService {

    private static final String NOT_FOUND_MESSAGE = "评论不存在";
    private static final int MAX_KEYWORD_LENGTH = 50;

    private final AdminCommentMapper adminCommentMapper;
    private final CommentMapper commentMapper;
    private final InteractionCounterMapper counterMapper;

    public AdminCommentService(AdminCommentMapper adminCommentMapper, CommentMapper commentMapper,
            InteractionCounterMapper counterMapper) {
        this.adminCommentMapper = adminCommentMapper;
        this.commentMapper = commentMapper;
        this.counterMapper = counterMapper;
    }

    /** 后台评论分页：仅未删评论，JOIN 评论者昵称头像与攻略标题；关键词匹配评论内容或攻略标题。 */
    public PageResult<AdminCommentVO> page(Integer pageNum, Integer pageSize, String keyword, Long articleId) {
        Page<AdminCommentVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<AdminCommentVO> result = adminCommentMapper.selectAdminPage(page,
                normalizeKeywordLike(keyword), articleId);
        return PageResult.of(result);
    }

    /** 管理员强制删除违规评论：不存在或已删 → 404；条件逻辑删成功才扣减 comment_count。 */
    @Transactional
    public void delete(Long id) {
        // @TableLogic 自动过滤 deleted = 1：已删或不存在均返回 null → 404
        Comment comment = id == null ? null : commentMapper.selectById(id);
        if (comment == null) {
            throw new BizException(404, NOT_FOUND_MESSAGE);
        }
        if (adminCommentMapper.logicDeleteById(id) == 0) {
            // 并发双删：另一请求已置 deleted = 1，本请求整体回滚、不重复扣减
            throw new BizException(404, NOT_FOUND_MESSAGE);
        }
        counterMapper.decreaseCommentCount(comment.getArticleId());
    }

    private String normalizeKeywordLike(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        if (!StringUtils.hasText(trimmed)) {
            return null;
        }
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            trimmed = trimmed.substring(0, MAX_KEYWORD_LENGTH);
        }
        return trimmed.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}