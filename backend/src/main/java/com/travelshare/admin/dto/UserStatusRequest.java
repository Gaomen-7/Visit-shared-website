package com.travelshare.admin.dto;

/**
 * 禁用 / 启用账号入参：status 1 启用、0 禁用。
 */
public class UserStatusRequest {

    private Long id;
    private Integer status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
