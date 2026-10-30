package com.travelshare.article.dto;

import java.util.List;

/**
 * 发布 / 编辑攻略的请求体（POST /api/article、PUT /api/article/{id}）。
 *
 * <p>{@code action} 决定校验档位：{@code saveDraft} 只要求标题；{@code submit} 全字段校验后组合提交。
 * 服务端独立执行同一规则表，前端校验只是 UX。
 */
public class ArticleSaveRequest {

    private String title;
    private Long destinationId;
    private List<Long> tagIds;
    private String coverImg;
    private String content;
    private Integer days;
    private Integer cost;
    private String action;

    /**
     * 客户端打开表单时看到的 status 快照（可选）。
     *
     * <p>并发场景下用它表达「我基于哪一态做这次修改」：与服务端当前态不符即乐观锁拒绝，
     * 避免作者在管理员已下架后仍按旧意图撤回。缺省时按服务端当前态查表迁移。
     */
    private Integer expectedStatus;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(Long destinationId) {
        this.destinationId = destinationId;
    }

    public List<Long> getTagIds() {
        return tagIds;
    }

    public void setTagIds(List<Long> tagIds) {
        this.tagIds = tagIds;
    }

    public String getCoverImg() {
        return coverImg;
    }

    public void setCoverImg(String coverImg) {
        this.coverImg = coverImg;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Integer getDays() {
        return days;
    }

    public void setDays(Integer days) {
        this.days = days;
    }

    public Integer getCost() {
        return cost;
    }

    public void setCost(Integer cost) {
        this.cost = cost;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public Integer getExpectedStatus() {
        return expectedStatus;
    }

    public void setExpectedStatus(Integer expectedStatus) {
        this.expectedStatus = expectedStatus;
    }
}
