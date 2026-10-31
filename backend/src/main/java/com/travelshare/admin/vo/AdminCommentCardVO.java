package com.travelshare.admin.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 后台评论巡查行：评论内容、评论人（昵称 + 用户名）、发表时间，
 * 以及所属攻略的 id / 标题 / 五态状态 / 是否已逻辑删——支撑「定位所属攻略 + 已删攻略溯源」。
 *
 * <p>{@code deleted} 是评论自身的逻辑删旗标：后台全集原则下列表包含已删评论并带标注。
 */
public class AdminCommentCardVO {

    private Long id;
    private String content;
    private String authorNickname;
    private String authorUsername;
    private Long articleId;
    private String articleTitle;
    private Integer articleStatus;
    private Integer articleDeleted;
    private Integer deleted;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getAuthorNickname() {
        return authorNickname;
    }

    public void setAuthorNickname(String authorNickname) {
        this.authorNickname = authorNickname;
    }

    public String getAuthorUsername() {
        return authorUsername;
    }

    public void setAuthorUsername(String authorUsername) {
        this.authorUsername = authorUsername;
    }

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public String getArticleTitle() {
        return articleTitle;
    }

    public void setArticleTitle(String articleTitle) {
        this.articleTitle = articleTitle;
    }

    public Integer getArticleStatus() {
        return articleStatus;
    }

    public void setArticleStatus(Integer articleStatus) {
        this.articleStatus = articleStatus;
    }

    public Integer getArticleDeleted() {
        return articleDeleted;
    }

    public void setArticleDeleted(Integer articleDeleted) {
        this.articleDeleted = articleDeleted;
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
