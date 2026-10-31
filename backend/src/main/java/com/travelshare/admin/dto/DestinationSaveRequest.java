package com.travelshare.admin.dto;

/**
 * 目的地新增 / 编辑的请求体：名称 / 简介 / 排序值 / 封面图。
 * 归一化与校验集中在 AdminDestinationService；封面图只存上传接口返回的相对 URL。
 */
public class DestinationSaveRequest {

    private String name;
    private String intro;
    private Integer sort;
    private String coverImg;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public String getCoverImg() {
        return coverImg;
    }

    public void setCoverImg(String coverImg) {
        this.coverImg = coverImg;
    }
}
