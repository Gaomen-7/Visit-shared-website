package com.travelshare.admin.vo;

import java.util.List;

/**
 * 数据看板单一 overview 聚合响应（spec 实现定案 #9）：四项指标 + 五态分布 + 热门攻略 TOP10。
 */
public class AdminDashboardOverviewVO {

    /** 全部未删除注册用户（含 ADMIN 与禁用者）。 */
    private long userTotal;

    /** 未删除全状态攻略数（管道视角，五态都计）。 */
    private long articleTotal;

    /** 当日零点起 create_time 的未删除用户数。 */
    private long todayNewUsers;

    /** 当日零点起 create_time 的未删除攻略数（五态都计）。 */
    private long todayNewArticles;

    private ArticleStatusDistributionVO statusDistribution;
    private List<AdminTopArticleVO> topArticles;

    public AdminDashboardOverviewVO() {
    }

    public AdminDashboardOverviewVO(long userTotal, long articleTotal,
                                    long todayNewUsers, long todayNewArticles,
                                    ArticleStatusDistributionVO statusDistribution,
                                    List<AdminTopArticleVO> topArticles) {
        this.userTotal = userTotal;
        this.articleTotal = articleTotal;
        this.todayNewUsers = todayNewUsers;
        this.todayNewArticles = todayNewArticles;
        this.statusDistribution = statusDistribution;
        this.topArticles = topArticles;
    }

    public long getUserTotal() {
        return userTotal;
    }

    public void setUserTotal(long userTotal) {
        this.userTotal = userTotal;
    }

    public long getArticleTotal() {
        return articleTotal;
    }

    public void setArticleTotal(long articleTotal) {
        this.articleTotal = articleTotal;
    }

    public long getTodayNewUsers() {
        return todayNewUsers;
    }

    public void setTodayNewUsers(long todayNewUsers) {
        this.todayNewUsers = todayNewUsers;
    }

    public long getTodayNewArticles() {
        return todayNewArticles;
    }

    public void setTodayNewArticles(long todayNewArticles) {
        this.todayNewArticles = todayNewArticles;
    }

    public ArticleStatusDistributionVO getStatusDistribution() {
        return statusDistribution;
    }

    public void setStatusDistribution(ArticleStatusDistributionVO statusDistribution) {
        this.statusDistribution = statusDistribution;
    }

    public List<AdminTopArticleVO> getTopArticles() {
        return topArticles;
    }

    public void setTopArticles(List<AdminTopArticleVO> topArticles) {
        this.topArticles = topArticles;
    }
}
