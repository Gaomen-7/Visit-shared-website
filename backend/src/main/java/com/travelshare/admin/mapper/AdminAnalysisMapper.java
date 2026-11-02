package com.travelshare.admin.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.travelshare.admin.vo.AnalysisActiveHourCellVO;
import com.travelshare.admin.vo.AnalysisActiveUserVO;
import com.travelshare.admin.vo.AnalysisContentProfileVO;
import com.travelshare.admin.vo.AnalysisDailyCountVO;
import com.travelshare.admin.vo.AnalysisDestinationCountVO;
import com.travelshare.admin.vo.AnalysisInteractionTotalsVO;
import com.travelshare.admin.vo.AnalysisTagCountVO;
import com.travelshare.admin.vo.AnalysisUserStatusDistributionVO;

/**
 * 数据分析的只读聚合（FR-STATS-01）。复杂跨表聚合集中在这里，业务 Service 不内联 SQL。
 *
 * <p>口径与看板一致：发布量趋势计未删除全状态（五态都计）；用户维度计未删除注册用户。
 */
@Mapper
public interface AdminAnalysisMapper {

    /**
     * 「全部」范围的起点：库内未删除攻略最早 create_time 所在的日期（yyyy-MM-dd）。
     * 无攻略时返回 null。
     */
    String selectEarliestArticleDay();

    /**
     * 攻略发布量按天分桶：未删除全状态，{@code [start, endExclusive)} 区间内按 create_time 日期分组。
     * 只返回有数据的天，缺口由 Service 补 0。
     */
    List<AnalysisDailyCountVO> selectArticleDailyCounts(@Param("start") LocalDateTime start,
                                                        @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 注册用户数按天分桶：未删除用户，{@code [start, endExclusive)} 区间内按 user.create_time 日期分组。
     * 只返回有数据的天，缺口由 Service 补 0。
     */
    List<AnalysisDailyCountVO> selectUserDailyCounts(@Param("start") LocalDateTime start,
                                                     @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 点赞量按天分桶：like_record 按 create_time 日期分组（取消即删行，无逻辑删除旗标）。
     * 只返回有数据的天，缺口由 Service 补 0。
     */
    List<AnalysisDailyCountVO> selectLikeDailyCounts(@Param("start") LocalDateTime start,
                                                     @Param("endExclusive") LocalDateTime endExclusive);

    /** 收藏量按天分桶：collect_record 按 create_time 日期分组（取消即删行）。 */
    List<AnalysisDailyCountVO> selectCollectDailyCounts(@Param("start") LocalDateTime start,
                                                        @Param("endExclusive") LocalDateTime endExclusive);

    /** 评论量按天分桶：未逻辑删 comment 按 create_time 日期分组。 */
    List<AnalysisDailyCountVO> selectCommentDailyCounts(@Param("start") LocalDateTime start,
                                                        @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 互动率原始计数：三项互动总数与浏览量总数，统计范围均为未删除全状态攻略。
     * 比值与「分母为 0 记 0」在 Service 层计算。
     */
    AnalysisInteractionTotalsVO selectInteractionTotals();

    /** 未删除注册用户按 status 分组计数（1 启用 / 0 禁用）。 */
    AnalysisUserStatusDistributionVO selectUserStatusDistribution();

    /**
     * 活跃用户 TOP{@code limit}：未删除且四项行为数合计大于 0 的用户，
     * 合计 DESC、并列按 user_id ASC 破缺。
     *
     * <p>四项 = 发布攻略数（未删除全状态）+ 点赞数 + 收藏数 + 评论数（剔除已逻辑删）。
     */
    List<AnalysisActiveUserVO> selectActiveUsers(@Param("limit") int limit);

    /**
     * 标签词云：{@code article_tag ⋈ tag} 的分组计数，仅前台可见攻略参与计数、标签未逻辑删；
     * 按出现次数 DESC、并列 tag_id ASC，取 TOP {@code limit}。每项形如 {name, value}。
     */
    List<AnalysisTagCountVO> selectTagCounts(@Param("limit") int limit,
                                             @Param("approvedStatus") int approvedStatus);

    /**
     * 目的地热度：仅前台可见攻略按 destination_id 计数 DESC、并列 destination_id ASC，取 TOP {@code limit}。
     */
    List<AnalysisDestinationCountVO> selectDestinationCounts(@Param("limit") int limit,
                                                             @Param("approvedStatus") int approvedStatus);

    /**
     * 发布时段热力原始计数：前台可见攻略按 MySQL {@code WEEKDAY()} × {@code HOUR()} 交叉分组，
     * 区间 {@code [start, endExclusive)}。只返回有数据的格子，缺口由 Service 补 0 成 7×24。
     */
    List<AnalysisActiveHourCellVO> selectActiveHourCounts(@Param("start") LocalDateTime start,
                                                          @Param("endExclusive") LocalDateTime endExclusive,
                                                          @Param("approvedStatus") int approvedStatus);

    /**
     * 内容画像总览：前台可见攻略用到的未删除标签种类数 + 覆盖的目的地数（destination_id 非空）。
     */
    AnalysisContentProfileVO selectContentProfileTotals(@Param("approvedStatus") int approvedStatus);
}
