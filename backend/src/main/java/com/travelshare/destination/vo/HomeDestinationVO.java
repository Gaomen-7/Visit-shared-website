package com.travelshare.destination.vo;

/**
 * 首页热门目的地入口（H2，公开档）：目的地主键、名称、封面图与该目的地下的前台可见攻略数。
 *
 * <p>{@code coverImg} 可空，缺失时前端走占位图；{@code articleCount} 只计
 * {@code status=通过 且 deleted=0} 的攻略；0 篇目的地不排除、排尾部（排序由服务端完成）。
 */
public class HomeDestinationVO {

    private Long id;
    private String name;
    private String coverImg;
    private Long articleCount;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCoverImg() {
        return coverImg;
    }

    public void setCoverImg(String coverImg) {
        this.coverImg = coverImg;
    }

    public Long getArticleCount() {
        return articleCount;
    }

    public void setArticleCount(Long articleCount) {
        this.articleCount = articleCount;
    }
}
