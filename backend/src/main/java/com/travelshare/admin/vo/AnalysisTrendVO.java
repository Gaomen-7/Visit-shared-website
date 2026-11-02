package com.travelshare.admin.vo;

import java.util.List;

/**
 * 趋势折线响应（FR-STATS-01）：按天连续分桶的序列。
 *
 * <p>{@code dates} 与各计数数组下标一一对应；无数据的天已经补 0，
 * 因此各数组长度恒相等且日期连续，前端可以直接画连续折线。
 * 已有曲线：攻略发布量、注册用户数、点赞 / 收藏 / 评论量；后续内容画像维度不改既有字段语义。
 */
public class AnalysisTrendVO {

    /** 本次生效的时间范围：7d / 30d / all（缺省 30d）。 */
    private String range;

    /** 连续日期序列（yyyy-MM-dd，升序，含今天）。 */
    private List<String> dates;

    /** 攻略发布量：未删除全状态按 create_time 日期分桶。 */
    private List<Long> articleCounts;

    /** 注册用户数：未删除用户按 user.create_time 日期分桶，与 {@code dates} 下标一一对应。 */
    private List<Long> userCounts;

    /** 点赞数：like_record 按 create_time 日期分桶（取消即删行，无逻辑删除旗标）。 */
    private List<Long> likeCounts;

    /** 收藏数：collect_record 按 create_time 日期分桶（取消即删行）。 */
    private List<Long> collectCounts;

    /** 评论数：未逻辑删 comment 按 create_time 日期分桶。 */
    private List<Long> commentCounts;

    public AnalysisTrendVO() {
    }

    public AnalysisTrendVO(String range, List<String> dates, List<Long> articleCounts,
                           List<Long> userCounts, List<Long> likeCounts,
                           List<Long> collectCounts, List<Long> commentCounts) {
        this.range = range;
        this.dates = dates;
        this.articleCounts = articleCounts;
        this.userCounts = userCounts;
        this.likeCounts = likeCounts;
        this.collectCounts = collectCounts;
        this.commentCounts = commentCounts;
    }

    public String getRange() {
        return range;
    }

    public void setRange(String range) {
        this.range = range;
    }

    public List<String> getDates() {
        return dates;
    }

    public void setDates(List<String> dates) {
        this.dates = dates;
    }

    public List<Long> getArticleCounts() {
        return articleCounts;
    }

    public void setArticleCounts(List<Long> articleCounts) {
        this.articleCounts = articleCounts;
    }

    public List<Long> getUserCounts() {
        return userCounts;
    }

    public void setUserCounts(List<Long> userCounts) {
        this.userCounts = userCounts;
    }

    public List<Long> getLikeCounts() {
        return likeCounts;
    }

    public void setLikeCounts(List<Long> likeCounts) {
        this.likeCounts = likeCounts;
    }

    public List<Long> getCollectCounts() {
        return collectCounts;
    }

    public void setCollectCounts(List<Long> collectCounts) {
        this.collectCounts = collectCounts;
    }

    public List<Long> getCommentCounts() {
        return commentCounts;
    }

    public void setCommentCounts(List<Long> commentCounts) {
        this.commentCounts = commentCounts;
    }
}
