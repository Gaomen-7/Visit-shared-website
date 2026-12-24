package com.travelshare.article.vo;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.NoArgsConstructor;

/** 作者侧写操作返回体：{id, status, title, updateTime}。 */
@Data
@NoArgsConstructor
public class ArticleWriteVO {

    private Long id;

    private Integer status;

    private String title;

    private LocalDateTime updateTime;

    public ArticleWriteVO(Long id, Integer status, String title, LocalDateTime updateTime) {
        this.id = id;
        this.status = status;
        this.title = title;
        this.updateTime = updateTime;
    }
}