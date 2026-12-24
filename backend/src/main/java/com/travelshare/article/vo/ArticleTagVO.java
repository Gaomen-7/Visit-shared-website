package com.travelshare.article.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 攻略标签展示项（仅未逻辑删除的标签，GDD FR-ADMIN-TAG-01）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleTagVO {

    private Long id;
    private String name;
}