package com.travelshare.admin.dto;

/**
 * 角色分配入参：role 仅 USER / ADMIN 两值，管理员仅经此产生。
 */
public class UserRoleRequest {

    private Long id;
    private String role;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
