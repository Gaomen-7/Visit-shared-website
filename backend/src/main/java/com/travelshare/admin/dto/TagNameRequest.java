package com.travelshare.admin.dto;

/**
 * 标签新增 / 改名的请求体：只有名称一个字段，归一化与校验集中在 AdminTagService。
 */
public class TagNameRequest {

    private String name;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
