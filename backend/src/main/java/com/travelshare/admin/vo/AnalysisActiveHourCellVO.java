package com.travelshare.admin.vo;

/**
 * 发布时段热力的一格（GDD §7.1）：{@code weekday} 取 MySQL {@code WEEKDAY()} 语义
 * （0 周一 … 6 周日），{@code hour} 取 {@code HOUR()} 语义（0–23），{@code count} 为该格攻略数。
 */
public class AnalysisActiveHourCellVO {

    private int weekday;
    private int hour;
    private long count;

    public AnalysisActiveHourCellVO() {
    }

    public AnalysisActiveHourCellVO(int weekday, int hour, long count) {
        this.weekday = weekday;
        this.hour = hour;
        this.count = count;
    }

    public int getWeekday() {
        return weekday;
    }

    public void setWeekday(int weekday) {
        this.weekday = weekday;
    }

    public int getHour() {
        return hour;
    }

    public void setHour(int hour) {
        this.hour = hour;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
