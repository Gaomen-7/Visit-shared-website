package com.travelshare.article.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.article.dto.ArticleManageQuery;
import com.travelshare.article.dto.ArticleSaveRequest;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.vo.ArticleSaveVO;
import com.travelshare.article.vo.MyArticleCardVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.tag.mapper.TagMapper;

/**
 * 攻略作者侧写路径：发布（双动作）/ 编辑重审 / 逻辑删除 / 我的发布。
 *
 * <p>一切状态迁移经 {@link ArticleStateMachine} 查期望边，由 {@code ArticleMapper.updateStatus}
 * 的条件更新执行；本类不散落「当前是 X 态就……」的私有判断。
 */
@Service
public class ArticleAuthoringService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private static final int MAX_TITLE_LENGTH = 50;
    private static final int MAX_CONTENT_LENGTH = 50000;
    private static final int MAX_TAGS = 3;
    private static final int MAX_DAYS = 365;
    private static final int MAX_COST = 999999;

    /** 富文本白名单：保留图文排版常用标签，剥掉脚本与事件属性。 */
    private static final Safelist CONTENT_SAFELIST = Safelist.basicWithImages()
            .addTags("h1", "h2", "h3", "h4", "s", "del", "hr");

    private final ArticleMapper articleMapper;
    private final TagMapper tagMapper;

    public ArticleAuthoringService(ArticleMapper articleMapper, TagMapper tagMapper) {
        this.articleMapper = articleMapper;
        this.tagMapper = tagMapper;
    }

    /**
     * 首次发布。存草稿只落 draft；提交审核是组合提交：同一事务内插入 draft 再走边①。
     * 校验失败时事务整体回滚，不会留下半截草稿。
     */
    @Transactional
    public ArticleSaveVO create(Long userId, ArticleSaveRequest request) {
        boolean submit = requireSubmitAction(request.getAction());
        List<Long> tags = distinctTags(request.getTagIds());
        String title = trimToNull(request.getTitle());
        String coverImg = trimToNull(request.getCoverImg());
        String filteredContent = filterContent(request.getContent());
        String contentText = extractText(filteredContent);
        validate(title, request.getDestinationId(), tags, coverImg, contentText,
                request.getDays(), request.getCost(), submit);

        Article article = new Article();
        article.setUserId(userId);
        article.setDestinationId(request.getDestinationId());
        article.setTitle(title);
        article.setCoverImg(coverImg);
        article.setContent(filteredContent);
        article.setContentText(contentText);
        article.setDays(request.getDays());
        article.setCost(request.getCost());
        article.setViewCount(0);
        article.setLikeCount(0);
        article.setCollectCount(0);
        article.setCommentCount(0);
        article.setStatus(ArticleStateMachine.DRAFT);
        article.setDeleted(0);
        articleMapper.insert(article);

        rebuildTags(article.getId(), tags);

        int status = ArticleStateMachine.DRAFT;
        if (submit) {
            ArticleStateMachine.Edge birth = ArticleStateMachine.requireSubmit(ArticleStateMachine.DRAFT);
            status = applyStatus(article.getId(), birth.getFromStatus(), birth.getToStatus(), null, true);
        }
        return new ArticleSaveVO(article.getId(), status);
    }

    /**
     * 编辑自己的攻略。存草稿按当前态走边④ / ⑤ / ⑧；提交审核是组合提交（落草稿 + 边①）。
     * 待审中完全锁定；他人攻略 403；状态被并发改变时条件更新返回 0 行 → 乐观锁拒绝。
     */
    @Transactional
    public ArticleSaveVO update(Long userId, Long id, ArticleSaveRequest request) {
        Article existing = requireOwned(id, userId);
        if (request.getExpectedStatus() != null
                && request.getExpectedStatus().intValue() != existing.getStatus()) {
            throw new BizException(400, "内容状态已变更，请刷新后重试");
        }
        if (existing.getStatus() == ArticleStateMachine.PENDING) {
            throw new BizException(400, "待审核中的内容不可编辑或删除");
        }

        boolean submit = requireSubmitAction(request.getAction());
        // 从「我的发布」直接点提交审核时请求体只有 action：沿用既有内容与标签。
        // 只要带了任何正文侧字段，就按表单提交处理，避免「漏传标题」被静默当成复用。
        boolean reuseExisting = submit && isEmptyForm(request);
        List<Long> tags = reuseExisting && request.getTagIds() == null
                ? tagMapper.selectActiveTagIds(id)
                : distinctTags(request.getTagIds());

        String title = reuseExisting ? existing.getTitle() : trimToNull(request.getTitle());
        Long destinationId = reuseExisting ? existing.getDestinationId() : request.getDestinationId();
        String coverImg = reuseExisting ? existing.getCoverImg() : trimToNull(request.getCoverImg());
        String filteredContent = reuseExisting ? existing.getContent()
                : filterContent(request.getContent());
        String contentText = reuseExisting ? existing.getContentText() : extractText(filteredContent);
        Integer days = reuseExisting ? existing.getDays() : request.getDays();
        Integer cost = reuseExisting ? existing.getCost() : request.getCost();

        validate(title, destinationId, tags, coverImg, contentText, days, cost, submit);

        Article editable = new Article();
        editable.setId(id);
        editable.setTitle(title);
        editable.setDestinationId(destinationId);
        editable.setCoverImg(coverImg);
        editable.setContent(filteredContent);
        editable.setContentText(contentText);
        editable.setDays(days);
        editable.setCost(cost);
        if (articleMapper.updateContent(editable) == 0) {
            throw notFound();
        }
        if (!reuseExisting && request.getTagIds() != null) {
            rebuildTags(id, tags);
        }

        int currentStatus = existing.getStatus();
        int finalStatus;
        if (submit) {
            finalStatus = submitCombination(id, currentStatus);
        } else {
            ArticleStateMachine.Edge edge = ArticleStateMachine.requireSaveDraft(currentStatus);
            finalStatus = applyStatus(id, edge.getFromStatus(), edge.getToStatus(), null, false);
        }
        return new ArticleSaveVO(id, finalStatus);
    }

    /** 组合提交：先按当前态落草稿（draft 自身跳过），再走唯一的出生边①。 */
    private int submitCombination(Long id, int currentStatus) {
        if (currentStatus != ArticleStateMachine.DRAFT) {
            ArticleStateMachine.Edge toDraft = ArticleStateMachine.requireSaveDraft(currentStatus);
            applyStatus(id, toDraft.getFromStatus(), toDraft.getToStatus(), null, false);
        }
        ArticleStateMachine.Edge birth = ArticleStateMachine.requireSubmit(ArticleStateMachine.DRAFT);
        return applyStatus(id, birth.getFromStatus(), birth.getToStatus(), null, true);
    }

    /** 作者逻辑删除：待审不可删；已删 / 不存在统一按不可见处理，删除后不可复活。 */
    @Transactional
    public void delete(Long userId, Long id) {
        Article existing = requireOwned(id, userId);
        if (existing.getStatus() == ArticleStateMachine.PENDING) {
            throw new BizException(400, "待审核中的内容不可编辑或删除");
        }
        if (articleMapper.deleteById(id) == 0) {
            throw notFound();
        }
    }

    public PageResult<MyArticleCardVO> myPage(Long userId, ArticleManageQuery query) {
        normalize(query);
        IPage<MyArticleCardVO> result = articleMapper.selectMinePage(
                new Page<>(query.getPageNum(), query.getPageSize()), userId, query.getStatus());
        return PageResult.of(result);
    }

    /**
     * 条件更新执行器：affected = 0 → 状态已被并发方改变，后到者收到明确提示。
     */
    private int applyStatus(Long id, int fromStatus, int toStatus, String reason, boolean clearReason) {
        int affected = articleMapper.updateStatus(id, fromStatus, toStatus, reason, clearReason);
        if (affected == 0) {
            throw new BizException(400, "内容状态已变更，请刷新后重试");
        }
        return toStatus;
    }

    private Article requireOwned(Long id, Long userId) {
        Article article = articleMapper.selectById(id);
        if (article == null) {
            throw notFound();
        }
        if (!article.getUserId().equals(userId)) {
            throw new BizException(403, "无权限操作该内容");
        }
        return article;
    }

    private BizException notFound() {
        return new BizException(404, "内容不存在或不可见");
    }

    private boolean requireSubmitAction(String action) {
        if (ArticleStateMachine.ACTION_SUBMIT.equals(action)) {
            return true;
        }
        if (ArticleStateMachine.ACTION_SAVE_DRAFT.equals(action)) {
            return false;
        }
        throw new BizException(400, "action 只支持 saveDraft 或 submit");
    }

    /** 直接重投的判定：请求体除 action / expectedStatus 外没有任何正文侧字段。 */
    private boolean isEmptyForm(ArticleSaveRequest request) {
        return request.getTitle() == null
                && request.getDestinationId() == null
                && request.getTagIds() == null
                && request.getCoverImg() == null
                && request.getContent() == null
                && request.getDays() == null
                && request.getCost() == null;
    }

    /**
     * 双档校验。标题是两档共通的最低存储要求；上线的构成性字段（目的地 / 标签非空 / 封面 / 正文）
     * 只在 submit 档强制。但「可落库值的边界」（标签数、天数、花费、正文长度）在草稿档同样生效：
     * 这是存储层防脏数据，不是上线门槛——否则草稿可以写入后台与前台都无法消费的越界值。
     * 该收紧是有意行为，由 {@code draftTierAlsoAppliesStoredValueBoundaries} 固定。
     */
    private void validate(String title, Long destinationId, List<Long> tags, String coverImg,
                          String contentText, Integer days, Integer cost, boolean submit) {
        if (title == null) {
            throw new BizException(400, "标题不能为空");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new BizException(400, "标题长度不能超过 50 个字符");
        }
        if (tags.size() > MAX_TAGS) {
            throw new BizException(400, "标签最多选择 3 个");
        }
        if (days != null && (days < 1 || days > MAX_DAYS)) {
            throw new BizException(400, "行程天数需在 1–365 之间");
        }
        if (cost != null && (cost < 0 || cost > MAX_COST)) {
            throw new BizException(400, "人均花费需在 0–999999 元之间");
        }
        if (contentText.length() > MAX_CONTENT_LENGTH) {
            throw new BizException(400, "正文长度不能超过 50000 个字符");
        }
        if (submit) {
            if (destinationId == null) {
                throw new BizException(400, "请选择目的地");
            }
            if (tags.isEmpty()) {
                throw new BizException(400, "请选择 1–3 个标签");
            }
            if (coverImg == null) {
                throw new BizException(400, "请上传封面图");
            }
            if (contentText.trim().isEmpty()) {
                throw new BizException(400, "正文不能为空");
            }
        }
    }

    /** 标签关联整体重建：只写仍然有效的标签，标签逻辑删后不再入新关联。 */
    private void rebuildTags(Long articleId, List<Long> tags) {
        tagMapper.deleteRelations(articleId);
        if (tags.isEmpty()) {
            return;
        }
        List<Long> active = tagMapper.selectExistingActiveIds(tags);
        if (!active.isEmpty()) {
            tagMapper.insertRelations(articleId, active);
        }
    }

    private List<Long> distinctTags(List<Long> tags) {
        if (tags == null || tags.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long tagId : tags) {
            if (tagId != null) {
                distinct.add(tagId);
            }
        }
        return new ArrayList<>(distinct);
    }

    private String filterContent(String content) {
        return Jsoup.clean(content == null ? "" : content, CONTENT_SAFELIST);
    }

    private String extractText(String filteredContent) {
        return Jsoup.parse(filteredContent).text();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
        if (query.getStatus() != null
                && (query.getStatus() < ArticleStateMachine.DRAFT
                || query.getStatus() > ArticleStateMachine.OFF)) {
            throw new BizException(400, "status 只支持 0–4");
        }
    }
}
