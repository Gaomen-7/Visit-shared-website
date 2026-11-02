package com.travelshare.admin.service;

import com.travelshare.common.BizException;

/**
 * 分析页时间范围的唯一语义收口点（GDD §7.1）：
 * {@code 7d} 近 7 天 / {@code 30d} 近 30 天 / {@code all} 全部；缺省 {@code 30d}。
 *
 * <p>非法取值一律按 400 业务拒绝，不静默回落——静默回落会让管理员以为自己看的是近 7 天。
 * 后续维度的趋势接口与缓存键都复用本枚举的 {@link #value()}，不各自解析字符串。
 */
public enum AnalysisRange {

    LAST_7_DAYS("7d", 7),
    LAST_30_DAYS("30d", 30),
    ALL("all", 0);

    /** 未显式传 range 时的默认范围。 */
    public static final String DEFAULT_VALUE = "30d";

    private final String value;

    /** 窗口天数；{@link #ALL} 不用该字段（起点取自库内最早记录）。 */
    private final int days;

    AnalysisRange(String value, int days) {
        this.value = value;
        this.days = days;
    }

    public String value() {
        return value;
    }

    public int days() {
        return days;
    }

    public boolean isAll() {
        return this == ALL;
    }

    /**
     * 解析查询参数：null（未传）按默认近 30 天；其余只接受三个字面量。
     *
     * @throws BizException 400：非法取值，绝不回落默认值
     */
    public static AnalysisRange parse(String raw) {
        if (raw == null) {
            return LAST_30_DAYS;
        }
        for (AnalysisRange range : values()) {
            if (range.value.equals(raw)) {
                return range;
            }
        }
        throw new BizException(400, "时间范围不合法，可选值：7d / 30d / all");
    }
}
