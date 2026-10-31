package com.travelshare.admin.dto;

/**
 * 重置密码入参。结果恒为固定默认密码 123456，不接收新密码字段。
 */
public class UserPasswordResetRequest {

    private Long id;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
