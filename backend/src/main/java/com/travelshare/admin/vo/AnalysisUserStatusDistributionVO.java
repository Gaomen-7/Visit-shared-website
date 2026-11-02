package com.travelshare.admin.vo;

/**
 * 分析页用户状态分布（未删除注册用户按 status 分组计数）：1 启用 / 0 禁用。
 *
 * <p>与看板「用户总数 = 未删除注册用户（含 ADMIN 与禁用者）」同一口径，
 * 两项之和恒等于未删除用户总数，不随时间范围变化。
 */
public class AnalysisUserStatusDistributionVO {

    private long enabled;
    private long disabled;

    public long getEnabled() {
        return enabled;
    }

    public void setEnabled(long enabled) {
        this.enabled = enabled;
    }

    public long getDisabled() {
        return disabled;
    }

    public void setDisabled(long disabled) {
        this.disabled = disabled;
    }
}
