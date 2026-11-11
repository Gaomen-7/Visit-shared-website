package com.travelshare.article.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.article.dto.ArticleAuditRequest;
import com.travelshare.article.dto.ArticleManageQuery;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.vo.AdminArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;

/**
 * 后台审核侧：四态列表（缺省为三态治理队列）、内容查看、四个治理动作。
 *
 * <p>四条管理员边（②③⑥⑦）全部经 {@link ArticleStateMachine#requireAudit} 查期望态；
 * 实际迁移由条件更新执行，affected = 0 即乐观锁拒绝。
 */
@Service
public class ArticleAuditService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_REASON_LENGTH = 255;

    private final ArticleMapper articleMapper;
    private final ArticleService articleService;

    public ArticleAuditService(ArticleMapper articleMapper, ArticleService articleService) {
        this.articleMapper = articleMapper;
        this.articleService = articleService;
    }

    public PageResult<AdminArticleCardVO> page(ArticleManageQuery query) {
        normalize(query);
        IPage<AdminArticleCardVO> result = articleMapper.selectAdminPage(
                new Page<>(query.getPageNum(), query.getPageSize()), query.getStatus());
        return PageResult.of(result);
    }

    /** 后台读路径：非删除任意态可看完整内容与理由，且不计浏览量。 */
    public ArticleDetailVO detail(Long id) {
        return articleService.manageDetail(id);
    }

    @Transactional
    public void audit(ArticleAuditRequest request) {
        if (request.getId() == null) {
            throw new BizException(400, "缺少攻略 id");
        }
        Article article = articleMapper.selectById(request.getId());
        if (article == null) {
            throw new BizException(404, "内容不存在或不可见");
        }
        if (request.getExpectedStatus() != null
                && request.getExpectedStatus().intValue() != article.getStatus()) {
            throw new BizException(400, "内容状态已变更，请刷新后重试");
        }

        String action = request.getAction();
        String reason = trimToNull(request.getReason());
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new BizException(400, "理由长度不能超过 255 个字符");
        }
        if ((ArticleStateMachine.ACTION_REJECT.equals(action)
                || ArticleStateMachine.ACTION_OFF.equals(action)) && reason == null) {
            throw new BizException(400, ArticleStateMachine.ACTION_REJECT.equals(action)
                    ? "驳回理由不能为空" : "下架原因不能为空");
        }

        // 先查允许迁移表：不在边集内的动作按 400 拒绝；再以条件更新兜住并发。
        ArticleStateMachine.Edge edge = ArticleStateMachine.requireAudit(action, article.getStatus());
        String reasonToWrite = ArticleStateMachine.ACTION_REJECT.equals(action)
                || ArticleStateMachine.ACTION_OFF.equals(action) ? reason : null;
        boolean clearReason = ArticleStateMachine.shouldClearReason(edge.getToStatus());
        int affected = articleMapper.updateStatus(article.getId(), edge.getFromStatus(),
                edge.getToStatus(), reasonToWrite, clearReason);
        if (affected == 0) {
            throw new BizException(400, "内容状态已变更，请刷新后重试");
        }
    }

    private void normalize(ArticleManageQuery query) {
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
        if (query.getStatus() != null && !isAuditListStatus(query.getStatus())) {
            throw new BizException(400, "status 只支持 1 待审 / 2 通过 / 3 驳回 / 4 下架");
        }
    }

    /**
     * 审核工作台可显式筛选的四态。驳回态只读：SRS §1.3 边集不含 rejected 出发的迁移，作者重投在作者侧完成。
     *
     * <p>缺省（不传 status）仍回落 Mapper 的 {@code IN (1, 2, 4)} 三态治理队列，草稿与驳回不进默认列表。
     */
    private boolean isAuditListStatus(int status) {
        return status == ArticleStateMachine.PENDING || status == ArticleStateMachine.APPROVED
                || status == ArticleStateMachine.REJECTED || status == ArticleStateMachine.OFF;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
