package com.travelshare.admin.vo;

/**
 * 标签词云的一项（GDD §7.1）：{@code name} 为标签名、{@code value} 为该标签在前台可见攻略上的出现次数。
 *
 * <p>数据源是 {@code article_tag ⋈ tag} 的分组计数，不对正文做分词——标签是结构化数据。
 */
public class AnalysisTagCountVO {

    private String name;
    private long value;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getValue() {
        return value;
    }

    public void setValue(long value) {
        this.value = value;
    }
}
