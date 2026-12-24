package com.travelshare.interact.dto;

import lombok.Data;

/** article 表三项互动计数的即时快照（仅用于写操作后回读最新值）。 */
@Data
public class ArticleCounts {

    private Integer likeCount;
    private Integer collectCount;
    private Integer commentCount;
}