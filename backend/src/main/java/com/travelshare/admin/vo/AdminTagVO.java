package com.travelshare.admin.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 后台标签全量行：后台全集原则下列表包含已逻辑删除的标签并带 {@code deleted} 旗标供溯源。
 */
public class AdminTagVO {

    private Long id;
    private String name;
    private Integer deleted;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public AdminTagVO() {
    }

    public AdminTagVO(Long id, String name, Integer deleted, LocalDateTime createTime) {
        this.id = id;
        this.name = name;
        this.deleted = deleted;
        this.createTime = createTime;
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

    public Integer getDeleted() {
        return deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
