package com.travelshare.carousel.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * carousel 表实体。跳转目标是类型化对象选择器（targetType + targetId），不存自由文本外链（方案 §7.2）。
 */
@TableName("carousel")
@Data
public class Carousel {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String imgUrl;

    /** ARTICLE / DESTINATION。 */
    private String targetType;

    private Long targetId;

    /** 排序，升序。 */
    private Integer sort;

    /** 1 启用 / 0 停用。 */
    private Integer status;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}