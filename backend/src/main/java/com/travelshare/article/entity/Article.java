package com.travelshare.article.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** article 表实体。status 为五态状态机（0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架），deleted 为逻辑删除旗标。 */
@TableName("article")
@Data
public class Article {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long destinationId;

    private String title;

    /** 富文本正文（已过 HtmlSanitizer 白名单过滤）。 */
    private String content;

    /** 纯文本副本（关键词搜索用，GDD §6.2 增量列）。 */
    private String contentText;

    private String coverImg;

    private Integer days;

    private Integer cost;

    private Integer viewCount;

    private Integer likeCount;

    private Integer collectCount;

    private Integer commentCount;

    private Integer status;

    /** 驳回 / 下架理由留痕；draft→pending 迁移时置空（GDD §0.1）。 */
    private String rejectReason;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}