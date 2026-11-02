package com.travelshare.admin.vo;

import java.util.List;

/**
 * 目的地热度排行响应（GDD §7.1）：仅统计前台可见攻略，按 destination_id 计数 DESC、
 * 并列 destination_id ASC，取 TOP 10。
 *
 * <p>本块为全站累计快照，不随时间范围变化；{@code range} 仅回显本次生效范围。
 */
public class AnalysisDestinationRankVO {

    private String range;
    private List<AnalysisDestinationCountVO> destinations;

    public AnalysisDestinationRankVO() {
    }

    public AnalysisDestinationRankVO(String range, List<AnalysisDestinationCountVO> destinations) {
        this.range = range;
        this.destinations = destinations;
    }

    public String getRange() {
        return range;
    }

    public void setRange(String range) {
        this.range = range;
    }

    public List<AnalysisDestinationCountVO> getDestinations() {
        return destinations;
    }

    public void setDestinations(List<AnalysisDestinationCountVO> destinations) {
        this.destinations = destinations;
    }
}
