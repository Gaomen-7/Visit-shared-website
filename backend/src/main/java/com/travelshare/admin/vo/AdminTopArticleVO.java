package com.travelshare.admin.vo;

/**
 * 看板热门攻略 TOP10 行：仅前台可见攻略，按最热公式排序（GDD §0.5）。
 * 热度分 = like_count + collect_count。
 */
public class AdminTopArticleVO {

    private Long id;
    private String title;
    private Integer likeCount;
    private Integer collectCount;

    /** 最热公式主键：like_count + collect_count。 */
    private Integer heatScore;

    public AdminTopArticleVO() {
    }

    public AdminTopArticleVO(Long id, String title, Integer likeCount,
                             Integer collectCount, Integer heatScore) {
        this.id = id;
        this.title = title;
        this.likeCount = likeCount;
        this.collectCount = collectCount;
        this.heatScore = heatScore;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Integer getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(Integer likeCount) {
        this.likeCount = likeCount;
    }

    public Integer getCollectCount() {
        return collectCount;
    }

    public void setCollectCount(Integer collectCount) {
        this.collectCount = collectCount;
    }

    public Integer getHeatScore() {
        return heatScore;
    }

    public void setHeatScore(Integer heatScore) {
        this.heatScore = heatScore;
    }
}
