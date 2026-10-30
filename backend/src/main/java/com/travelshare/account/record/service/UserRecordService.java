package com.travelshare.account.record.service;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.account.record.mapper.UserRecordMapper;
import com.travelshare.account.record.vo.CollectRecordVO;
import com.travelshare.account.record.vo.CommentRecordVO;
import com.travelshare.account.record.vo.LikeRecordVO;

/**
 * 个人中心三列表（A6 半边）：我的收藏 / 我的点赞 / 评论记录。
 *
 * <p>三个端点各自独立分页；分页参数口径沿用 {@code ArticleService.normalize}：
 * 默认 pageSize = 10、上限 50 截断、{@code pageNum < 1} 或 {@code pageSize < 1} → 400。
 * 可见性过滤全部落在 {@link UserRecordMapper} 的 SQL 里（下架 / 驳回 / 逻辑删条目直接从列表消失，
 * 不做灰显，total 即过滤后条数）。用户身份由 Controller 从 Token 解析后传入，本类不接受作者参数。
 */
@Service
public class UserRecordService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final UserRecordMapper userRecordMapper;

    public UserRecordService(UserRecordMapper userRecordMapper) {
        this.userRecordMapper = userRecordMapper;
    }

    /** 我的收藏：记录时间 DESC、并列记录 id DESC。 */
    public PageResult<CollectRecordVO> collectPage(Long userId, Integer pageNum, Integer pageSize) {
        int[] paging = normalize(pageNum, pageSize);
        IPage<CollectRecordVO> page = userRecordMapper.selectCollectPage(
                new Page<>(paging[0], paging[1]), userId, ArticleVisibility.APPROVED);
        return PageResult.of(page);
    }

    /** 我的点赞：排序与可见性口径同收藏。 */
    public PageResult<LikeRecordVO> likePage(Long userId, Integer pageNum, Integer pageSize) {
        int[] paging = normalize(pageNum, pageSize);
        IPage<LikeRecordVO> page = userRecordMapper.selectLikePage(
                new Page<>(paging[0], paging[1]), userId, ArticleVisibility.APPROVED);
        return PageResult.of(page);
    }

    /** 评论记录：仅本人未删评论，所属攻略前台可见。 */
    public PageResult<CommentRecordVO> commentPage(Long userId, Integer pageNum, Integer pageSize) {
        int[] paging = normalize(pageNum, pageSize);
        IPage<CommentRecordVO> page = userRecordMapper.selectCommentPage(
                new Page<>(paging[0], paging[1]), userId, ArticleVisibility.APPROVED);
        return PageResult.of(page);
    }

    /**
     * 分页参数归一（与 {@code ArticleService.normalize} 同一口径，本模块不改 ArticleService）：
     * 缺省 pageNum = 1、pageSize = 10；小于 1 → 400；超过上限按 50 截断而不是报错。
     */
    private int[] normalize(Integer pageNum, Integer pageSize) {
        int num = pageNum == null ? 1 : pageNum;
        int size = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (num < 1) {
            throw new BizException(400, "pageNum 必须大于等于 1");
        }
        if (size < 1) {
            throw new BizException(400, "pageSize 必须大于等于 1");
        }
        if (size > MAX_PAGE_SIZE) {
            size = MAX_PAGE_SIZE;
        }
        return new int[] {num, size};
    }
}
