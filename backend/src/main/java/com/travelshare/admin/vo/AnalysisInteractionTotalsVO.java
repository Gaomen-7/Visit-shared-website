package com.travelshare.admin.vo;

/**
 * 互动率的内部行投影（GDD §7.1）：三项互动总数 + 浏览量总数。
 *
 * <p>统计范围均为未删除全状态攻略（五态都计）。不直接对外返回——
 * Service 负责按「（点赞 + 收藏 + 评论）/ 浏览量」求比值，分母为 0 时记 0。
 */
public class AnalysisInteractionTotalsVO {

    /** 未删除攻略上的点赞记录数（取消即删行，无逻辑删除旗标）。 */
    private long likeTotal;

    /** 未删除攻略上的收藏记录数。 */
    private long collectTotal;

    /** 未删除攻略上未逻辑删的评论数。 */
    private long commentTotal;

    /** 未删除全状态攻略的浏览量合计。 */
    private long viewTotal;

    public long getLikeTotal() {
        return likeTotal;
    }

    public void setLikeTotal(long likeTotal) {
        this.likeTotal = likeTotal;
    }

    public long getCollectTotal() {
        return collectTotal;
    }

    public void setCollectTotal(long collectTotal) {
        this.collectTotal = collectTotal;
    }

    public long getCommentTotal() {
        return commentTotal;
    }

    public void setCommentTotal(long commentTotal) {
        this.commentTotal = commentTotal;
    }

    public long getViewTotal() {
        return viewTotal;
    }

    public void setViewTotal(long viewTotal) {
        this.viewTotal = viewTotal;
    }
}
