package com.travelshare.admin.vo;

/**
 * 重置密码结果：把固定默认密码带回前端，供操作反馈明示该值（无邮件通道）。
 */
public class ResetPasswordVO {

    private String password;

    public ResetPasswordVO() {
    }

    public ResetPasswordVO(String password) {
        this.password = password;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
