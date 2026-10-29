package com.travelshare.destination.vo;

/**
 * 目的地简介与图片（聚合页头部取数）：id / name / coverImg / intro。
 */
public class DestinationDetailVO {

    private Long id;
    private String name;
    private String coverImg;
    private String intro;

    public DestinationDetailVO() {
    }

    public DestinationDetailVO(Long id, String name, String coverImg, String intro) {
        this.id = id;
        this.name = name;
        this.coverImg = coverImg;
        this.intro = intro;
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
}
