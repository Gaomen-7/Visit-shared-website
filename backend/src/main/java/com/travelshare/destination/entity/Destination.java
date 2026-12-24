package com.travelshare.destination.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** destination 表实体。deleted 为逻辑删除旗标；名称唯一性由业务层在 deleted=0 范围内校验。 */
@TableName("destination")
@Data
public class Destination {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String coverImg;

    private String intro;

    /** 排序，升序。 */
    private Integer sort;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}