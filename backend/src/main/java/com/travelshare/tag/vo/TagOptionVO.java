package com.travelshare.tag.vo;

/**
 * 标签选项：筛选器与后续发布表单使用的最小字段集。
 */
public class TagOptionVO {

    private Long id;
    private String name;

    public TagOptionVO() {
    }

    public TagOptionVO(Long id, String name) {
        this.id = id;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
