package com.travelshare.admin.vo;

/**
 * 内容画像总览块（GDD §7.1）：仅统计前台可见攻略的口径摘要。
 *
 * <p>{@code tagCount} = 这些攻略实际用到的未删除标签种类数；
 * {@code destinationCount} = 这些攻略覆盖的目的地数（destination_id 非空且不重复）。
 * 两项均为全站累计快照，不随时间范围变化。
 */
public class AnalysisContentProfileVO {

    private long tagCount;
    private long destinationCount;

    public long getTagCount() {
        return tagCount;
    }

    public void setTagCount(long tagCount) {
        this.tagCount = tagCount;
    }

    public long getDestinationCount() {
        return destinationCount;
    }

    public void setDestinationCount(long destinationCount) {
        this.destinationCount = destinationCount;
    }
}
