package com.travelshare.admin.vo;

import lombok.Data;

/**
 * 按自然日聚合的中间行（Mapper 内部装配用，date 格式 yyyy-MM-dd）。
 */
@Data
public class AdminDailyCountVO {

    private String date;
    private long count;
}
