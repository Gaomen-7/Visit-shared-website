package com.travelshare.admin.vo;

import java.util.List;

/**
 * 标签词云响应（GDD §7.1）：仅统计前台可见攻略、标签未逻辑删，按出现次数 DESC 取 TOP 30。
 *
 * <p>本块为全站累计快照，不随时间范围变化；{@code range} 仅回显本次生效范围。
 */
public class AnalysisTagCloudVO {

    private String range;
    private List<AnalysisTagCountVO> tags;

    public AnalysisTagCloudVO() {
    }

    public AnalysisTagCloudVO(String range, List<AnalysisTagCountVO> tags) {
        this.range = range;
        this.tags = tags;
    }

    public String getRange() {
        return range;
    }

    public void setRange(String range) {
        this.range = range;
    }

    public List<AnalysisTagCountVO> getTags() {
        return tags;
    }

    public void setTags(List<AnalysisTagCountVO> tags) {
        this.tags = tags;
    }
}
