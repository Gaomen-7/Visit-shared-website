package com.travelshare.admin.vo;

/**
 * 攻略五态分布（未删除攻略按 status 分组计数）：
 * 0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。
 *
 * <p>五项之和恒等于攻略总数（未删除全状态），可作看板一致性断言的不变量。
 */
public class ArticleStatusDistributionVO {

    private long draft;
    private long pending;
    private long approved;
    private long rejected;
    private long off;

    public long getDraft() {
        return draft;
    }

    public void setDraft(long draft) {
        this.draft = draft;
    }

    public long getPending() {
        return pending;
    }

    public void setPending(long pending) {
        this.pending = pending;
    }

    public long getApproved() {
        return approved;
    }

    public void setApproved(long approved) {
        this.approved = approved;
    }

    public long getRejected() {
        return rejected;
    }

    public void setRejected(long rejected) {
        this.rejected = rejected;
    }

    public long getOff() {
        return off;
    }

    public void setOff(long off) {
        this.off = off;
    }
}
