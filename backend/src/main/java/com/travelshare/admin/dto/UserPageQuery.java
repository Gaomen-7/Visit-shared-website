package com.travelshare.admin.dto;

/**
 * 后台用户分页查询参数（GET /api/admin/user/page）。
 *
 * <p>keyword 同时匹配用户名与昵称（模糊）；role / status 缺省 = 不筛选。
 * 归一化与取值校验集中在 AdminUserService。
 */
public class UserPageQuery {

    private Integer pageNum;
    private Integer pageSize;
    private String keyword;
    private String role;
    private Integer status;

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
