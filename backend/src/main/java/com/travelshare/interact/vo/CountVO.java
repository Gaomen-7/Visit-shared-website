package com.travelshare.interact.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 互动写端点的响应 data：只回本次动作涉及的计数（另一个字段为 null 时不序列化）。
 *
 * <p>两个字段共用一份 VO，省掉两组同构的响应类；契约上点赞只回 {@code likeCount}、收藏只回 {@code collectCount}。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CountVO {

    private Integer likeCount;

    private Integer collectCount;

    public CountVO() {
    }

    private CountVO(Integer likeCount, Integer collectCount) {
        this.likeCount = likeCount;
        this.collectCount = collectCount;
    }

    public static CountVO ofLike(Integer likeCount) {
        return new CountVO(likeCount, null);
    }

    public static CountVO ofCollect(Integer collectCount) {
        return new CountVO(null, collectCount);
    }

    public Integer getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(Integer likeCount) {
        this.likeCount = likeCount;
    }

    public Integer getCollectCount() {
        return collectCount;
    }

    public void setCollectCount(Integer collectCount) {
        this.collectCount = collectCount;
    }
}
