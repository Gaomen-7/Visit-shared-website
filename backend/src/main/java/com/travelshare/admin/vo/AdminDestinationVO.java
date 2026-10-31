package com.travelshare.admin.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 后台目的地全量行：后台全集原则下列表包含已逻辑删除的目的地并带 {@code deleted} 旗标供溯源。
 */
public class AdminDestinationVO {

    private Long id;
    private String name;
    private String coverImg;
    private String intro;
    private Integer sort;
    private Integer deleted;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public AdminDestinationVO() {
    }

    public AdminDestinationVO(Long id, String name, String coverImg, String intro, Integer sort,
                              Integer deleted, LocalDateTime createTime) {
        this.id = id;
        this.name = name;
        this.coverImg = coverImg;
        this.intro = intro;
        this.sort = sort;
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

    public String getCoverImg() {
        return coverImg;
    }

    public void setCoverImg(String coverImg) {
        this.coverImg = coverImg;
    }

    public String getIntro() {
        return intro;
    }

    public void setIntro(String intro) {
        this.intro = intro;
    }

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer sort) {
        this.sort = sort;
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
