package com.travelshare.interact.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 评论条目 VO（方案 §8.2 评论契约）：id / content / 作者昵称 / 作者头像 / createTime + mine。
 *
 * <p>{@code mine} 是视角标记：请求带有效 Token 时比对评论作者得出，游客视角恒 false。
 * {@code userId} 只用于服务层比对归属，不序列化给前端（@JsonIgnore）。
 */
public class CommentVO {

    private Long id;

    private String content;

    private String authorNickname;

    private String authorAvatar;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /** 是否本人发表：仅用于前端决定「我的」标记与删除按钮。 */
    private Boolean mine = Boolean.FALSE;

    /** 评论作者 id：内部比对用，不进响应体（@JsonIgnore 标在 getter 上即可）。 */
    private Long userId;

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

    public String getAuthorAvatar() {
        return authorAvatar;
    }

    public void setAuthorAvatar(String authorAvatar) {
        this.authorAvatar = authorAvatar;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public Boolean getMine() {
        return mine;
    }

    public void setMine(Boolean mine) {
        this.mine = mine;
    }

    @JsonIgnore
    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }
}
