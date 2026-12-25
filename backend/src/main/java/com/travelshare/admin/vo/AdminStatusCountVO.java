package com.travelshare.admin.vo;

import lombok.Data;

/**
 * 攻略五态分布项（GET /api/admin/stats/charts，固定 0–4 共 5 项）。
 */
@Data
public class AdminStatusCountVO {

    private int status;
    private String label;
    private long count;
}
