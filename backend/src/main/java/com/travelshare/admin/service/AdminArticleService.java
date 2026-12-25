package com.travelshare.admin.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.admin.dto.AdminArticleAuditRequest;
import com.travelshare.admin.mapper.AdminArticleMapper;
import com.travelshare.admin.vo.AdminArticleListVO;
import com.travelshare.article.dto.ArticleTagRow;
import com.travelshare.article.entity.Article;
import com.travelshare.article.enums.ArticleStatus;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.mapper.ArticleReadMapper;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.article.vo.ArticleTagVO;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;

/**
 * 后台攻略审核与上下架治理（FR-AUDIT-01，状态机边 ②③⑥⑦）。
 *
 * <p>规则：
 * <ul>
 *   <li>后台列表 / 详情可见任意未删状态（含草稿 / 待审 / 驳回 / 下架），已删或不存在 → 404；</li>
 *   <li>详情只读：不累加 view_count（计数只随前台通过态公开读路径 +1）；</li>
 *   <li>四条迁移边全部走带期望状态的条件更新（乐观锁守卫），affected == 0 → 400「内容状态已变更，请刷新后重试」；</li>
 *   <li>驳回（边 ③）与下架（边 ⑥）理由必填，trim 后 1–500 字符，写入 reject_reason 覆盖旧值；</li>
 *   <li>通过（边 ②）与恢复上架（边 ⑦）不改写 reject_reason（GDD §0.1 理由留痕生命周期）；</li>
 *   <li>所有迁移不触碰四项计数字段（计数解耦）。</li>
 * </ul>
 */
@Service
public class AdminArticleService {

    private static final String CONFLICT_MESSAGE = "内容状态已变更，请刷新后重试";
    private static final String NOT_FOUND_MESSAGE = "攻略不存在";
    private static final String ACTION_APPROVE = "APPROVE";
    private static final String ACTION_REJECT = "REJECT";
    private static final int MIN_REASON_LENGTH = 1;
    private static final int MAX_REASON_LENGTH = 500;
    private static final int MAX_KEYWORD_LENGTH = 50;

    private final AdminArticleMapper adminArticleMapper;
    private final ArticleMapper articleMapper;
    private final ArticleReadMapper articleReadMapper;
    private final CacheService cacheService;

    public AdminArticleService(AdminArticleMapper adminArticleMapper, ArticleMapper articleMapper,
            ArticleReadMapper articleReadMapper, CacheService cacheService) {
        this.adminArticleMapper = adminArticleMapper;
        this.articleMapper = articleMapper;
        this.articleReadMapper = articleReadMapper;
        this.cacheService = cacheService;
    }

    /** 审核 / 下架 / 恢复上架提交后失效首页攻略与看板相关缓存（P1-3 写后主动失效矩阵）。 */
    private void evictArticleRelatedCaches() {
        cacheService.evictAfterCommit(CacheKeys.ARTICLE_CONTENT);
    }

    /** 后台攻略分页：五态全量未删，status 限定 0–4；关键词只匹配 title + content_text；标签批量装配。 */
    public PageResult<AdminArticleListVO> page(Integer pageNum, Integer pageSize, Integer status, String keyword,
            Long destinationId) {
        if (status != null && (status < ArticleStatus.DRAFT.getCode()
                || status > ArticleStatus.OFF_SHELF.getCode())) {
            throw new BizException(400, "状态参数不合法");
        }
        Page<AdminArticleListVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<AdminArticleListVO> result = adminArticleMapper.selectAdminPage(page, status,
                normalizeKeywordLike(keyword), destinationId);
        attachTags(result.getRecords());
        return PageResult.of(result);
    }

    /** 后台攻略详情：任意未删状态可见，不累加浏览量；不存在或已逻辑删除 → 404。 */
    public ArticleDetailVO detail(Long id) {
        ArticleDetailVO detail = id == null ? null : articleReadMapper.selectDetailById(id);
        if (detail == null) {
            throw new BizException(404, NOT_FOUND_MESSAGE);
        }
        detail.setTags(loadTags(id));
        return detail;
    }

    /** 审核（边 ② / 边 ③）：PUT /api/admin/article/audit。 */
    @Transactional
    public void audit(AdminArticleAuditRequest request) {
        if (request == null || request.getArticleId() == null) {
            throw new BizException(400, "缺少攻略 id");
        }
        String action = request.getAction();
        if (!ACTION_APPROVE.equals(action) && !ACTION_REJECT.equals(action)) {
            throw new BizException(400, "审核动作仅支持 APPROVE 或 REJECT");
        }
        Long articleId = request.getArticleId();
        // 目标不存在或已逻辑删除优先 404（先于理由校验，保证「已删攻略审核一律 404」）
        requireArticleExists(articleId);
        if (ACTION_APPROVE.equals(action)) {
            int affected = adminArticleMapper.transitWithExpectedStatus(articleId,
                    ArticleStatus.PENDING.getCode(), ArticleStatus.APPROVED.getCode());
            if (affected == 0) {
                throw new BizException(400, CONFLICT_MESSAGE);
            }
            evictArticleRelatedCaches();
            return;
        }
        String reason = normalizeReason(request.getRejectReason(), "驳回理由");
        int affected = adminArticleMapper.rejectWithExpectedStatus(articleId,
                ArticleStatus.PENDING.getCode(), ArticleStatus.REJECTED.getCode(), reason);
        if (affected == 0) {
            throw new BizException(400, CONFLICT_MESSAGE);
        }
        evictArticleRelatedCaches();
    }

    /** 违规下架（边 ⑥）：仅 APPROVED → OFF_SHELF；下架原因必填并写入 reject_reason（覆盖旧值）。 */
    @Transactional
    public void offShelf(Long id, String rejectReason) {
        requireArticleExists(id);
        String reason = normalizeReason(rejectReason, "下架原因");
        int affected = adminArticleMapper.rejectWithExpectedStatus(id,
                ArticleStatus.APPROVED.getCode(), ArticleStatus.OFF_SHELF.getCode(), reason);
        if (affected == 0) {
            throw new BizException(400, CONFLICT_MESSAGE);
        }
        evictArticleRelatedCaches();
    }

    /** 恢复上架（边 ⑦）：仅 OFF_SHELF → APPROVED；不改写 reject_reason（保留历史下架原因留痕）。 */
    @Transactional
    public void restore(Long id) {
        requireArticleExists(id);
        int affected = adminArticleMapper.transitWithExpectedStatus(id,
                ArticleStatus.OFF_SHELF.getCode(), ArticleStatus.APPROVED.getCode());
        if (affected == 0) {
            throw new BizException(400, CONFLICT_MESSAGE);
        }
        evictArticleRelatedCaches();
    }

    // ------------------------------------------------------------------
    // 校验与装配
    // ------------------------------------------------------------------

    /** MP 逻辑删自动过滤：不存在或 deleted = 1 一律 404（已删攻略不可审核 / 治理 / 恢复）。 */
    private void requireArticleExists(Long id) {
        Article article = id == null ? null : articleMapper.selectById(id);
        if (article == null) {
            throw new BizException(404, NOT_FOUND_MESSAGE);
        }
    }

    /** 理由 trim 后按 Unicode 码点计长 1–500（emoji 计 1 字符，与 VARCHAR(500) 语义一致）。 */
    private String normalizeReason(String raw, String label) {
        String trimmed = raw == null ? "" : raw.trim();
        int length = trimmed.codePointCount(0, trimmed.length());
        if (length < MIN_REASON_LENGTH || length > MAX_REASON_LENGTH) {
            throw new BizException(400, label + "需为 1-500 个字符");
        }
        return trimmed;
    }

    /** 关键词 trim 后空视为无条件；超 50 截断不报错；转义 LIKE 通配符（与读侧同口径）。 */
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

    private void attachTags(List<AdminArticleListVO> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(records.size());
        for (AdminArticleListVO record : records) {
            ids.add(record.getId());
        }
        Map<Long, List<ArticleTagVO>> grouped = new HashMap<>();
        for (ArticleTagRow row : articleReadMapper.selectActiveTagsByArticleIds(ids)) {
            grouped.computeIfAbsent(row.getArticleId(), key -> new ArrayList<>())
                    .add(new ArticleTagVO(row.getId(), row.getName()));
        }
        for (AdminArticleListVO record : records) {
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
}