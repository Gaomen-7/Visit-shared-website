package com.travelshare.admin.vo;

import java.util.List;

/**
 * 分析页热门攻略 TOP10 响应（FR-STATS-01）。
 *
 * <p>榜单行复用看板的 {@link AdminTopArticleVO}：仅前台可见，按最热公式排序（含并列破缺）。
 * 与看板不同的是按所选时间范围筛选攻略 create_time，切换范围后榜单随之变化。
 */
public class AnalysisTopArticlesVO {

    /** 本次生效的时间范围：7d / 30d / all（缺省 30d）。 */
    private String range;

    /** 热门攻略 TOP10，按最热公式排序；不足 10 条时按实际条数返回。 */
    private List<AdminTopArticleVO> articles;

    public AnalysisTopArticlesVO() {
    }

    public AnalysisTopArticlesVO(String range, List<AdminTopArticleVO> articles) {
        this.range = range;
        this.articles = articles;
    }

    public String getRange() {
        return range;
    }

    public void setRange(String range) {
        this.range = range;
    }

    public List<AdminTopArticleVO> getArticles() {
        return articles;
    }

    public void setArticles(List<AdminTopArticleVO> articles) {
        this.articles = articles;
    }
}
