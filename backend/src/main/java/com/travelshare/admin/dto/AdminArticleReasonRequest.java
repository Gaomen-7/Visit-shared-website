package com.travelshare.admin.dto;

import lombok.Data;

/** 后台攻略下架请求（FR-AUDIT-01，边 ⑥）：PUT /api/admin/article/{id}/off-shelf。 */
@Data
public class AdminArticleReasonRequest {

    /** 下架原因（必填，trim 后 1–500 字符；复用 reject_reason 字段留痕）。 */
    private String rejectReason;
}