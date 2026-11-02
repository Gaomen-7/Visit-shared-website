package com.travelshare.admin.vo;

/**
 * 分析聚合的内部行投影：某一天的计数（{@code DATE_FORMAT(create_time, '%Y-%m-%d')} 的别名）。
 *
 * <p>不直接对外返回——Service 负责把稀疏的「有天才有行」补成连续分桶后再组装响应。
 */
public class AnalysisDailyCountVO {

    private String day;
    private long count;

    public String getDay() {
        return day;
    }

    public void setDay(String day) {
        this.day = day;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
