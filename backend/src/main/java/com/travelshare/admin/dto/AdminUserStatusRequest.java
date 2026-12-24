package com.travelshare.admin.dto;

import lombok.Data;

/** 后台用户启用 / 禁用请求（FR-ADMIN-USER-01）：PUT /api/admin/user/{id}/status。 */
@Data
public class AdminUserStatusRequest {

    /** 1 启用 / 0 禁用，其余值一律 400。 */
    private Integer status;
}