package com.travelshare.admin.vo;

/**
 * 目的地热度排行的一行（GDD §7.1）：{@code destinationId}、{@code name} 与攻略数 {@code count}。
 */
public class AnalysisDestinationCountVO {

    private long destinationId;
    private String name;
    private long count;

    public long getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(long destinationId) {
        this.destinationId = destinationId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
