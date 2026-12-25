package com.travelshare.user.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

/**
 * 我的点赞 / 我的收藏列表行（GET /api/user/like/page、/api/user/collect/page，方案 §8.3）。
 *
 * <p>两列表 records 同构：articleId / title / coverImg / authorNickname / recordTime，
 * recordTime = 记录表 create_time（排序语义 = 最近一次行为时间，GDD §0.5）。
 */
@Data
public class UserRecordVO {

    private Long articleId;
    private String title;
    private String coverImg;
    private String authorNickname;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime recordTime;
}