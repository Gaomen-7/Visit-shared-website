package com.travelshare.user.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.article.dto.ArticleTagRow;
import com.travelshare.article.mapper.ArticleReadMapper;
import com.travelshare.article.vo.ArticleTagVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.user.mapper.UserCenterMapper;
import com.travelshare.user.vo.UserArticleVO;
import com.travelshare.user.vo.UserCommentVO;
import com.travelshare.user.vo.UserRecordVO;

/**
 * 个人中心四列表业务（FR-USER-04 我的发布 / FR-USER-05 点赞·收藏·评论记录，方案 §8.3）。
 *
 * <p>数据隔离：userId 一律由 Controller 从 {@code LoginUserContext.requireUserId()} 取得，
 * 任何接口都不接收客户端传入的 userId。分页统一走 {@link PageResult#normalizePageNum} /
 * {@link PageResult#normalizePageSize}（默认 10、上限 50）。
 *
 * <p>可见性口径（GDD §0.6）：
 * <ul>
 *   <li>我的发布：本人未删攻略五态全量；status 仅 0–4，非法值 400；排序 update_time DESC, id DESC；</li>
 *   <li>我的点赞 / 收藏：只显示前台可见攻略（status=2 AND deleted=0），SQL JOIN 层过滤；</li>
 *   <li>我的评论：评论未删且所属攻略前台可见；被下架 / 驳回 / 删除的条目直接从列表消失。</li>
 * </ul>
 * 标签批量装配（一条 SQL 取全部有效标签），无 N+1。
 */
@Service
public class UserCenterService {

    private static final int MIN_STATUS = 0;
    private static final int MAX_STATUS = 4;
    private static final String INVALID_STATUS_MESSAGE = "状态参数不合法，仅支持 0-4";

    private final UserCenterMapper userCenterMapper;
    private final ArticleReadMapper articleReadMapper;

    public UserCenterService(UserCenterMapper userCenterMapper, ArticleReadMapper articleReadMapper) {
        this.userCenterMapper = userCenterMapper;
        this.articleReadMapper = articleReadMapper;
    }

    /** 我的发布（FR-USER-04）：五态全量未删，status 可空；非法 status → 400（先于查库）。 */
    public PageResult<UserArticleVO> pageMyArticles(Long userId, Integer pageNum, Integer pageSize, Integer status) {
        if (status != null && (status < MIN_STATUS || status > MAX_STATUS)) {
            throw new BizException(400, INVALID_STATUS_MESSAGE);
        }
        Page<UserArticleVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<UserArticleVO> result = userCenterMapper.selectMyArticlePage(page, userId, status);
        attachActiveTags(result.getRecords());
        return PageResult.of(result);
    }

    /** 我的点赞（FR-USER-05）：仅前台可见攻略，记录时间 DESC、记录 id DESC 破缺。 */
    public PageResult<UserRecordVO> pageMyLikes(Long userId, Integer pageNum, Integer pageSize) {
        Page<UserRecordVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        return PageResult.of(userCenterMapper.selectMyLikePage(page, userId));
    }

    /** 我的收藏（FR-USER-05）：仅前台可见攻略，记录时间 DESC、记录 id DESC 破缺。 */
    public PageResult<UserRecordVO> pageMyCollects(Long userId, Integer pageNum, Integer pageSize) {
        Page<UserRecordVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        return PageResult.of(userCenterMapper.selectMyCollectPage(page, userId));
    }

    /** 我的评论（FR-USER-05）：仅未删评论且所属攻略前台可见，评论时间 DESC、评论 id DESC 破缺。 */
    public PageResult<UserCommentVO> pageMyComments(Long userId, Integer pageNum, Integer pageSize) {
        Page<UserCommentVO> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        return PageResult.of(userCenterMapper.selectMyCommentPage(page, userId));
    }

    /**
     * 批量装配有效标签：复用 T3 {@code selectActiveTagsByArticleIds}（JOIN tag.deleted = 0），
     * 已逻辑删除标签不展示（GDD FR-ADMIN-TAG-01 / HLD §3.2 剪裁 3）。
     */
    private void attachActiveTags(List<UserArticleVO> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(records.size());
        for (UserArticleVO record : records) {
            ids.add(record.getId());
        }
        Map<Long, List<ArticleTagVO>> grouped = new HashMap<>();
        for (ArticleTagRow row : articleReadMapper.selectActiveTagsByArticleIds(ids)) {
            grouped.computeIfAbsent(row.getArticleId(), key -> new ArrayList<>())
                    .add(new ArticleTagVO(row.getId(), row.getName()));
        }
        for (UserArticleVO record : records) {
            record.setTags(grouped.getOrDefault(record.getId(), Collections.emptyList()));
        }
    }
}