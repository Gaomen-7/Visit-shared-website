package com.travelshare.admin.vo;

import java.util.List;

/**
 * 分析页总览响应（FR-STATS-01）：内容维度块 + 用户维度块 + 互动维度块。
 *
 * <p>攻略总数与五态占比复用看板取数口径：未删除全状态（五态都计），
 * 因此两者不随时间范围变化，且 {@code statusDistribution} 之和恒等于 {@code articleTotal}。
 * 用户状态分布与活跃用户 TOP10 同为全站累计快照（未删除用户口径），不随时间范围变化。
 * 互动维度当前落一个互动率数字（三张行为表分子 / 未删除全状态攻略浏览量分母，分母为 0 记 0），
 * 同为累计快照；内容画像维度落标签种类数与覆盖目的地数，口径同词云 / 目的地排行。
 */
public class AnalysisOverviewVO {

    /** 本次生效的时间范围：7d / 30d / all（缺省 30d）。 */
    private String range;

    /** 未删除全状态攻略数（与看板一致，五态都计）。 */
    private long articleTotal;

    /** 未删除攻略按 status 分组计数（五项之和恒等于 {@code articleTotal}）。 */
    private ArticleStatusDistributionVO statusDistribution;

    /** 未删除注册用户按 status 分组计数（启用 / 禁用），与看板用户总数同一口径。 */
    private AnalysisUserStatusDistributionVO userStatusDistribution;

    /** 活跃用户 TOP10：四项行为数合计 DESC，并列按用户 id ASC；不足 10 条时按实际条数返回。 */
    private List<AnalysisActiveUserVO> activeUsers;

    /**
     * 互动率 =（点赞 + 收藏 + 评论总数）/ 浏览量总数，统计范围为未删除全状态攻略；
     * 分母为 0 时记 0。全站累计快照，不随时间范围变化。
     */
    private double interactionRate;

    /**
     * 内容画像总览块：前台可见攻略用到的标签种类数与覆盖目的地数，累计快照，不随时间范围变化。
     */
    private AnalysisContentProfileVO contentProfile;

    public AnalysisOverviewVO() {
    }

    public AnalysisOverviewVO(String range, long articleTotal,
                              ArticleStatusDistributionVO statusDistribution,
                              AnalysisUserStatusDistributionVO userStatusDistribution,
                              List<AnalysisActiveUserVO> activeUsers,
                              double interactionRate,
                              AnalysisContentProfileVO contentProfile) {
        this.range = range;
        this.articleTotal = articleTotal;
        this.statusDistribution = statusDistribution;
        this.userStatusDistribution = userStatusDistribution;
        this.activeUsers = activeUsers;
        this.interactionRate = interactionRate;
        this.contentProfile = contentProfile;
    }

    public String getRange() {
        return range;
    }

    public void setRange(String range) {
        this.range = range;
    }

    public long getArticleTotal() {
        return articleTotal;
    }

    public void setArticleTotal(long articleTotal) {
        this.articleTotal = articleTotal;
    }

    public ArticleStatusDistributionVO getStatusDistribution() {
        return statusDistribution;
    }

    public void setStatusDistribution(ArticleStatusDistributionVO statusDistribution) {
        this.statusDistribution = statusDistribution;
    }

    public AnalysisUserStatusDistributionVO getUserStatusDistribution() {
        return userStatusDistribution;
    }

    public void setUserStatusDistribution(AnalysisUserStatusDistributionVO userStatusDistribution) {
        this.userStatusDistribution = userStatusDistribution;
    }

    public List<AnalysisActiveUserVO> getActiveUsers() {
        return activeUsers;
    }

    public void setActiveUsers(List<AnalysisActiveUserVO> activeUsers) {
        this.activeUsers = activeUsers;
    }

    public double getInteractionRate() {
        return interactionRate;
    }

    public void setInteractionRate(double interactionRate) {
        this.interactionRate = interactionRate;
    }

    public AnalysisContentProfileVO getContentProfile() {
        return contentProfile;
    }

    public void setContentProfile(AnalysisContentProfileVO contentProfile) {
        this.contentProfile = contentProfile;
    }
}
