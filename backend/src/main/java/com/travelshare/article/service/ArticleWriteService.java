package com.travelshare.article.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.travelshare.article.dto.ArticleSaveRequest;
import com.travelshare.article.entity.Article;
import com.travelshare.article.enums.ArticleStatus;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.mapper.ArticleTagMapper;
import com.travelshare.article.vo.ArticleWriteVO;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.common.BizException;
import com.travelshare.common.HtmlSanitizer;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.mapper.DestinationMapper;
import com.travelshare.tag.entity.Tag;
import com.travelshare.tag.mapper.TagMapper;

/**
 * 作者侧攻略写业务与状态机迁移编排（SRS §1.3 / GDD §0.1 / FR-ART-01 / FR-ART-05）。
 *
 * <p>核心约束：
 * <ul>
 *   <li>一切状态迁移使用带期望状态条件的条件更新（乐观锁守卫），affected == 0 → 400 冲突提示；</li>
 *   <li>组合提交（首次发布或编辑后提交）= 单事务内先落草稿（status=0）再迁移待审（status=1），出生边唯一为 draft；</li>
 *   <li>编辑不比较内容差异，不修改 reject_reason，不清零四项计数；</li>
 *   <li>pending（status=1）锁定：编辑 / 快捷提交 / 删除全部拒绝；</li>
 *   <li>逻辑删除只置 deleted=1，不动 status 列，删除后不可复活。</li>
 * </ul>
 */
@Service
public class ArticleWriteService {

    private static final String ACTION_DRAFT = "DRAFT";
    private static final String ACTION_SUBMIT = "SUBMIT";

    private static final int MAX_TITLE_LENGTH = 50;
    private static final int MAX_TAG_COUNT = 3;
    private static final int MAX_COVER_IMG_LENGTH = 255;
    private static final String COVER_IMG_PREFIX = "/uploads/";
    private static final int MAX_CONTENT_LENGTH = 50000;
    private static final int MIN_DAYS = 1;
    private static final int MAX_DAYS = 365;
    private static final int MIN_COST = 0;
    private static final int MAX_COST = 999999;

    private static final String CONFLICT_MESSAGE = "内容状态已变更，请刷新后重试";

    private final ArticleMapper articleMapper;
    private final ArticleTagMapper articleTagMapper;
    private final DestinationMapper destinationMapper;
    private final TagMapper tagMapper;
    private final CacheService cacheService;

    public ArticleWriteService(ArticleMapper articleMapper, ArticleTagMapper articleTagMapper,
            DestinationMapper destinationMapper, TagMapper tagMapper, CacheService cacheService) {
        this.articleMapper = articleMapper;
        this.articleTagMapper = articleTagMapper;
        this.destinationMapper = destinationMapper;
        this.tagMapper = tagMapper;
        this.cacheService = cacheService;
    }

    /** 作者写操作（发布 / 编辑撤回 / 快捷提交 / 删除）提交后失效首页攻略与看板相关缓存（P1-3）。 */
    private void evictArticleRelatedCaches() {
        cacheService.evictAfterCommit(CacheKeys.ARTICLE_CONTENT);
    }

    /**
     * 发布攻略（FR-ART-01）：
     * DRAFT = 草稿档校验后插入 status=0；SUBMIT = 提交档校验后同事务「先落草稿再迁移待审」（组合提交）。
     */
    @Transactional
    public ArticleWriteVO create(Long userId, ArticleSaveRequest request) {
        String action = requireValidAction(request);
        boolean submit = ACTION_SUBMIT.equals(action);
        ValidatedContent content = validateForSave(request, submit);

        Article article = new Article();
        article.setUserId(userId);
        article.setDestinationId(content.destinationId());
        article.setTitle(content.title());
        article.setContent(content.content());
        article.setContentText(content.contentText());
        article.setCoverImg(content.coverImg());
        article.setDays(content.days());
        article.setCost(content.cost());
        article.setViewCount(0);
        article.setLikeCount(0);
        article.setCollectCount(0);
        article.setCommentCount(0);
        article.setStatus(ArticleStatus.DRAFT.getCode());
        article.setRejectReason(null);
        article.setDeleted(0);
        articleMapper.insert(article);

        replaceTags(article.getId(), content.tagIds());

        if (submit) {
            transitionToPending(article.getId(), userId, ArticleStatus.DRAFT.getCode());
        }
        evictArticleRelatedCaches();
        return loadWriteVO(article.getId());
    }

    /**
     * 编辑攻略 / 编辑即撤回 / 组合重投（FR-ART-05）：
     * 查记录（404）→ 属主（403）→ pending 锁定（400）→ 按 action 执行条件更新（乐观锁）与标签重建。
     */
    @Transactional
    public ArticleWriteVO update(Long userId, Long id, ArticleSaveRequest request) {
        Article article = requireOwnedArticle(userId, id);
        if (article.getStatus() == ArticleStatus.PENDING.getCode()) {
            throw new BizException(400, "攻略待审核中，暂不可编辑");
        }

        String action = requireValidAction(request);
        boolean submit = ACTION_SUBMIT.equals(action);
        ValidatedContent content = validateForSave(request, submit);
        int expectedStatus = article.getStatus();

        // ① 内容字段 + status=DRAFT（覆盖边 ④/⑤/⑧ 与 draft→draft；不比对内容差异，不动 reject_reason 与四项计数）
        int affected = articleMapper.updateContentWithExpectedStatus(id, userId, content.destinationId(),
                content.title(), content.content(), content.contentText(), content.coverImg(),
                content.days(), content.cost(), ArticleStatus.DRAFT.getCode(), expectedStatus);
        if (affected == 0) {
            throw new BizException(400, CONFLICT_MESSAGE);
        }

        // ② 同事务重建 article_tag（删旧插新）
        replaceTags(id, content.tagIds());

        // ③ 组合提交：在同一事务内把刚落草的记录迁移至待审（置空 reject_reason）
        if (submit) {
            transitionToPending(id, userId, ArticleStatus.DRAFT.getCode());
        }
        evictArticleRelatedCaches();
        return loadWriteVO(id);
    }

    /**
     * 快捷提交审核（无请求体）：对库内现有数据执行提交档完整性校验后迁移至 PENDING 并置空 reject_reason。
     */
    @Transactional
    public ArticleWriteVO quickSubmit(Long userId, Long id) {
        Article article = requireOwnedArticle(userId, id);
        int currentStatus = article.getStatus();
        if (currentStatus == ArticleStatus.PENDING.getCode()) {
            throw new BizException(400, "攻略待审核中，暂不可提交审核");
        }
        if (currentStatus == ArticleStatus.APPROVED.getCode()) {
            throw new BizException(400, "攻略已通过审核，暂不可直接重新提交");
        }
        if (currentStatus != ArticleStatus.DRAFT.getCode()
                && currentStatus != ArticleStatus.REJECTED.getCode()
                && currentStatus != ArticleStatus.OFF_SHELF.getCode()) {
            throw new BizException(400, "当前状态不可提交审核");
        }

        validateStoredForSubmit(article);
        transitionToPending(id, userId, currentStatus);
        evictArticleRelatedCaches();
        return loadWriteVO(id);
    }

    /**
     * 作者逻辑删除自己的攻略：pending 锁定拒绝；条件更新只置 deleted=1，不修改 status 列。
     */
    @Transactional
    public void delete(Long userId, Long id) {
        Article article = requireOwnedArticle(userId, id);
        if (article.getStatus() == ArticleStatus.PENDING.getCode()) {
            throw new BizException(400, "攻略待审核中，暂不可删除");
        }
        int affected = articleMapper.logicDeleteWithExpectedStatus(id, userId, article.getStatus());
        if (affected == 0) {
            throw new BizException(400, CONFLICT_MESSAGE);
        }
        evictArticleRelatedCaches();
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    private String requireValidAction(ArticleSaveRequest request) {
        String action = request == null ? null : request.getAction();
        if (!ACTION_DRAFT.equals(action) && !ACTION_SUBMIT.equals(action)) {
            throw new BizException(400, "操作类型仅支持 DRAFT 或 SUBMIT");
        }
        return action;
    }

    /**
     * 按档位校验并归一化：草稿档最小要求仅标题；提交档额外要求目的地 / 1–3 个标签 / 封面 / 正文。
     * 富文本在此完成白名单过滤与纯文本抽取（每次保存必做）。
     */
    private ValidatedContent validateForSave(ArticleSaveRequest request, boolean submit) {
        // 标题：两档均必填，trim 后 1–50
        String rawTitle = request.getTitle();
        String title = rawTitle == null ? "" : rawTitle.trim();
        if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH) {
            throw new BizException(400, "标题长度需为 1-50 个字符");
        }

        // 目的地：提交档必填；非空时必须存在且未删除
        Long destinationId = request.getDestinationId();
        if (destinationId == null) {
            if (submit) {
                throw new BizException(400, "提交审核必须选择目的地");
            }
        } else if (!destinationExists(destinationId)) {
            throw new BizException(400, "所属目的地不存在或已删除");
        }

        // 标签：服务端去重；提交档必填 1–3 个，草稿档可空且去重后 ≤ 3 个；非空时全部须存在且未删除
        List<Long> tagIds = normalizeTagIds(request.getTagIds());
        if (submit && tagIds.isEmpty()) {
            throw new BizException(400, "提交审核需选择 1-3 个标签");
        }
        if (tagIds.size() > MAX_TAG_COUNT) {
            throw new BizException(400, "标签最多选择 3 个");
        }
        if (!tagIds.isEmpty() && !allTagsExist(tagIds)) {
            throw new BizException(400, "所选标签不存在或已删除");
        }

        // 封面：提交档必填；非空时 ≤ 255 且须以 /uploads/ 开头
        String coverImg = trimToNull(request.getCoverImg());
        if (coverImg == null) {
            if (submit) {
                throw new BizException(400, "提交审核必须上传封面图");
            }
        } else if (!isValidCoverImg(coverImg)) {
            throw new BizException(400, "封面图地址不合法");
        }

        // 正文：原始长度 ≤ 50000；提交档要求纯文本非空或含至少一张合法图片
        String rawContent = request.getContent();
        if (rawContent != null && rawContent.length() > MAX_CONTENT_LENGTH) {
            throw new BizException(400, "正文长度不能超过 50000 个字符");
        }
        String sanitized = HtmlSanitizer.sanitize(rawContent);
        String plainText = HtmlSanitizer.extractPlainText(sanitized);
        if (submit && !hasSubstantiveContent(sanitized)) {
            throw new BizException(400, "提交审核必须填写正文内容");
        }

        // 行程天数：可选 1–365
        Integer days = request.getDays();
        if (days != null && (days < MIN_DAYS || days > MAX_DAYS)) {
            throw new BizException(400, "行程天数需为 1-365 的整数");
        }

        // 人均花费：可选 0–999999
        Integer cost = request.getCost();
        if (cost != null && (cost < MIN_COST || cost > MAX_COST)) {
            throw new BizException(400, "人均花费需为 0-999999 的整数");
        }

        return new ValidatedContent(destinationId, title, sanitized, plainText, coverImg, days, cost, tagIds);
    }

    /**
     * 快捷提交：对库内现有数据执行提交档完整性校验，缺失项一次性汇总为 400 提示。
     */
    private void validateStoredForSubmit(Article article) {
        List<String> problems = new ArrayList<>();

        String title = article.getTitle() == null ? "" : article.getTitle().trim();
        if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH) {
            problems.add("标题长度需为 1-50 个字符");
        }

        if (article.getDestinationId() == null || !destinationExists(article.getDestinationId())) {
            problems.add("所属目的地不存在或已删除");
        }

        String coverImg = trimToNull(article.getCoverImg());
        if (coverImg == null) {
            problems.add("请先上传封面图");
        } else if (!isValidCoverImg(coverImg)) {
            problems.add("封面图地址不合法");
        }

        String rawContent = article.getContent();
        if (!StringUtils.hasText(rawContent)) {
            problems.add("请填写正文内容");
        } else if (rawContent.length() > MAX_CONTENT_LENGTH) {
            problems.add("正文长度不能超过 50000 个字符");
        } else if (!hasSubstantiveContent(HtmlSanitizer.sanitize(rawContent))) {
            problems.add("请填写正文内容");
        }

        long activeTagCount = articleTagMapper.countActiveTags(article.getId());
        if (activeTagCount < 1) {
            problems.add("请选择 1-3 个标签");
        } else if (activeTagCount > MAX_TAG_COUNT) {
            problems.add("标签最多选择 3 个");
        }

        if (!problems.isEmpty()) {
            throw new BizException(400, String.join("；", problems));
        }
    }

    private List<Long> normalizeTagIds(List<Long> rawTagIds) {
        if (rawTagIds == null || rawTagIds.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long tagId : rawTagIds) {
            if (tagId == null || tagId <= 0) {
                throw new BizException(400, "所选标签不存在或已删除");
            }
            unique.add(tagId);
        }
        return new ArrayList<>(unique);
    }

    private boolean destinationExists(Long destinationId) {
        Long count = destinationMapper.selectCount(
                Wrappers.<Destination>lambdaQuery().eq(Destination::getId, destinationId));
        return count != null && count > 0;
    }

    private boolean allTagsExist(List<Long> tagIds) {
        Long count = tagMapper.selectCount(Wrappers.<Tag>lambdaQuery().in(Tag::getId, tagIds));
        return count != null && count == tagIds.size();
    }

    private boolean isValidCoverImg(String coverImg) {
        return coverImg.length() <= MAX_COVER_IMG_LENGTH && coverImg.startsWith(COVER_IMG_PREFIX);
    }

    /** 纯文本不可为空，或富文本包含至少一张合法图片（HtmlSanitizer 白名单过滤后的 img）。 */
    private boolean hasSubstantiveContent(String sanitizedHtml) {
        if (StringUtils.hasText(HtmlSanitizer.extractPlainText(sanitizedHtml))) {
            return true;
        }
        return sanitizedHtml != null && sanitizedHtml.matches("(?is).*<img\\b.*");
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // ------------------------------------------------------------------
    // 事务内公共动作
    // ------------------------------------------------------------------

    private Article requireOwnedArticle(Long userId, Long id) {
        // MP 逻辑删自动追加 deleted=0：不存在或已删均返回 null → 404（已删记录不可复活）
        Article article = id == null ? null : articleMapper.selectById(id);
        if (article == null) {
            throw new BizException(404, "攻略不存在");
        }
        if (!article.getUserId().equals(userId)) {
            throw new BizException(403, "无权限操作该攻略");
        }
        return article;
    }

    /** 提交审核迁移：条件更新 status=1、reject_reason=NULL（draft→pending，边 ①）。 */
    private void transitionToPending(Long id, Long userId, int expectedStatus) {
        int affected = articleMapper.submitWithExpectedStatus(id, userId, expectedStatus);
        if (affected == 0) {
            throw new BizException(400, CONFLICT_MESSAGE);
        }
    }

    /** article_tag 整体重建：先按 article_id 物理删除旧关联，再批量插入去重后的新关联。 */
    private void replaceTags(Long articleId, List<Long> tagIds) {
        articleTagMapper.deleteByArticleId(articleId);
        if (!tagIds.isEmpty()) {
            articleTagMapper.insertBatch(articleId, tagIds);
        }
    }

    private ArticleWriteVO loadWriteVO(Long id) {
        Article saved = articleMapper.selectById(id);
        return new ArticleWriteVO(saved.getId(), saved.getStatus(), saved.getTitle(), saved.getUpdateTime());
    }

    /** 校验并归一化后的可落库内容。 */
    private record ValidatedContent(Long destinationId, String title, String content, String contentText,
            String coverImg, Integer days, Integer cost, List<Long> tagIds) {
    }
}