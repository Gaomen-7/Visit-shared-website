package com.travelshare.article.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * article_tag 关联表实体（联合主键 article_id + tag_id，无 deleted 语义）。
 * 关联行随攻略保存整体重建（删旧插新），标签逻辑删后历史关联行留库不清理（HLD §3.2 剪裁 3）。
 */
@TableName("article_tag")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleTag {

    private Long articleId;

    private Long tagId;
}