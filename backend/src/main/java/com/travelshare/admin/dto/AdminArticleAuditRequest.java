package com.travelshare.admin.dto;

import lombok.Data;

/** 后台攻略审核请求（FR-AUDIT-01，边 ② 审核通过 / 边 ③ 审核驳回）：PUT /api/admin/article/audit。 */
@Data
public class AdminArticleAuditRequest {

    /** 目标攻略 id。 */
    private Long articleId;

    /** 审核动作：APPROVE（通过）/ REJECT（驳回）。 */
    private String action;

    /** 驳回理由（仅 REJECT 必填；字段名对齐方案 §8.1 rejectReason）。 */
    private String rejectReason;
}