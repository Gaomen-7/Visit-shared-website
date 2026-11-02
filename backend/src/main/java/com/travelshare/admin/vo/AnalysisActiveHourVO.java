package com.travelshare.admin.vo;

import java.util.List;

/**
 * 发布时段热力响应（GDD §7.1）：create_time 的「周几 × 小时」7×24 交叉计数，
 * 仅统计前台可见攻略，且受所选时间范围约束。
 *
 * <p>{@code cells} 恒为 168 格（7 天 × 24 小时），无发布记录的格子补 0，前端可直接铺满热力图。
 * {@code weekdays}（0 周一 … 6 周日）与 {@code hours}（0–23）给出坐标轴顺序。
 */
public class AnalysisActiveHourVO {

    private String range;
    private List<Integer> weekdays;
    private List<Integer> hours;
    private List<AnalysisActiveHourCellVO> cells;

    public AnalysisActiveHourVO() {
    }

    public AnalysisActiveHourVO(String range, List<Integer> weekdays, List<Integer> hours,
                                List<AnalysisActiveHourCellVO> cells) {
        this.range = range;
        this.weekdays = weekdays;
        this.hours = hours;
        this.cells = cells;
    }

    public String getRange() {
        return range;
    }

    public void setRange(String range) {
        this.range = range;
    }

    public List<Integer> getWeekdays() {
        return weekdays;
    }

    public void setWeekdays(List<Integer> weekdays) {
        this.weekdays = weekdays;
    }

    public List<Integer> getHours() {
        return hours;
    }

    public void setHours(List<Integer> hours) {
        this.hours = hours;
    }

    public List<AnalysisActiveHourCellVO> getCells() {
        return cells;
    }

    public void setCells(List<AnalysisActiveHourCellVO> cells) {
        this.cells = cells;
    }
}
