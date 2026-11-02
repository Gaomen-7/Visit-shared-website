package com.travelshare.admin.vo;

/**
 * 分析页活跃用户 TOP10 行（GDD §7.1）。
 *
 * <p>活跃度 = 发布攻略数（未删除全状态）+ 点赞数 + 收藏数 + 评论数（剔除已逻辑删），
 * 四项合计 DESC，并列按用户 id ASC 破缺。只列未删除且活跃度大于 0 的用户。
 */
public class AnalysisActiveUserVO {

    private Long userId;
    private String nickname;

    /** 发布攻略数：未删除全状态（五态都计）。 */
    private long articleCount;

    /** 点赞数：like_record 记录行数（取消即删行）。 */
    private long likeCount;

    /** 收藏数：collect_record 记录行数（取消即删行）。 */
    private long collectCount;

    /** 评论数：comment 未逻辑删行数。 */
    private long commentCount;

    /** 四项合计，即排序主键。 */
    private long activityScore;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public long getArticleCount() {
        return articleCount;
    }

    public void setArticleCount(long articleCount) {
        this.articleCount = articleCount;
    }

    public long getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(long likeCount) {
        this.likeCount = likeCount;
    }

    public long getCollectCount() {
        return collectCount;
    }

    public void setCollectCount(long collectCount) {
        this.collectCount = collectCount;
    }

    public long getCommentCount() {
        return commentCount;
    }

    public void setCommentCount(long commentCount) {
        this.commentCount = commentCount;
    }

    public long getActivityScore() {
        return activityScore;
    }

    public void setActivityScore(long activityScore) {
        this.activityScore = activityScore;
    }
}
