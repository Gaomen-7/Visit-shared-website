package com.travelshare.admin.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.travelshare.admin.vo.AdminTopArticleVO;
import com.travelshare.admin.vo.ArticleStatusDistributionVO;

/**
 * 数据看板只读聚合（AD4）：四项指标 + 五态分布 + 热门攻略 TOP10。
 * 查询口径见 spec 实现定案 #9；TOP10 的可见性条件复用 ArticleMapper 的 {@code frontVisible} 片段。
 */
@Mapper
public interface AdminDashboardMapper {

    /** 用户总数：全部未删除注册用户（含 ADMIN 与禁用者）。 */
    long countUndeletedUsers();

    /** 攻略总数：未删除全状态（管道视角五态都计）。 */
    long countUndeletedArticles();

    /** 今日新增用户：服务器本地时区当日零点起的 create_time。 */
    long countTodayNewUsers(@Param("todayStart") LocalDateTime todayStart);

    /** 今日新增攻略：服务器本地时区当日零点起的 create_time，未删除五态都计。 */
    long countTodayNewArticles(@Param("todayStart") LocalDateTime todayStart);

    /** 未删除攻略按 status 分组计数（0/1/2/3/4 五项）。 */
    ArticleStatusDistributionVO selectStatusDistribution();

    /**
     * 热门攻略 TOP10：仅前台可见，按最热公式排序（like+collect DESC、view DESC、id DESC）。
     *
     * <p>{@code start}/{@code endExclusive} 为空时不做时间筛选，看板即按此调用（口径不变）；
     * 分析页传入所选范围的时间窗，复用同一份取数实现，不写第二份聚合。
     */
    List<AdminTopArticleVO> selectTopArticles(@Param("approvedStatus") int approvedStatus,
                                              @Param("start") LocalDateTime start,
                                              @Param("endExclusive") LocalDateTime endExclusive);
}
