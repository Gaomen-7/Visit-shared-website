package com.travelshare.destination.vo;

/**
 * 目的地选项（筛选器 / 后续发布表单）：最小字段集 id / name。
 */
public class DestinationOptionVO {

    private Long id;
    private String name;

    public DestinationOptionVO() {
    }

    public DestinationOptionVO(Long id, String name) {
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
