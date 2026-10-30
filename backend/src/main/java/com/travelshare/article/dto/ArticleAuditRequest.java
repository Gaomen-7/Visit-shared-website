package com.travelshare.article.dto;

/** 管理员审核动作请求（PUT /api/admin/article/audit）。 */
public class ArticleAuditRequest {

    private Long id;
    private String action;
    private String reason;

    /** 审核列表打开时看到的状态快照；与当前态不符即乐观锁拒绝（可选）。 */
    private Integer expectedStatus;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Integer getExpectedStatus() {
        return expectedStatus;
    }

    public void setExpectedStatus(Integer expectedStatus) {
        this.expectedStatus = expectedStatus;
    }
}
