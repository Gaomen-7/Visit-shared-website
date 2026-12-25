package com.travelshare.admin.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.travelshare.admin.vo.AdminDailyCountVO;
import com.travelshare.admin.vo.AdminHotArticleVO;
import com.travelshare.admin.vo.AdminRankItemVO;
import com.travelshare.admin.vo.AdminStatusCountVO;

/**
 * 后台数据看板统计查询（FR-BOARD-01，纯只读 SQL 聚合，SQL 见 {@code resources/mapper/AdminStatsMapper.xml}）。
 *
 * <p>全部统计在数据库层以 COUNT / SUM / ORDER BY ... LIMIT 完成，不拉整表进内存，不写库、不引入缓存。
 */
@Mapper
public interface AdminStatsMapper {

    /** 用户总数：user.deleted = 0 的全部注册用户。 */
    long countUsers();

    /** 今日新增用户：未删用户中 create_time ∈ [start, end)，start = 当日零点、end = 次日零点。 */
    long countUsersCreatedBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 攻略总数：article.deleted = 0 的全状态攻略（五态都计）。 */
    long countArticles();

    /** 今日新增攻略：未删攻略中 create_time ∈ [start, end)。 */
    long countArticlesCreatedBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** 热门攻略 TOP：仅前台可见（status=2 AND deleted=0），最热公式 + id DESC 破缺。 */
    List<AdminHotArticleVO> selectHotArticles(@Param("limit") int limit);

    /** 近 N 天未删用户按自然日聚合：create_time ∈ [start, end)，按 date 升序。 */
    List<AdminDailyCountVO> selectUserDailyCounts(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    /** 近 N 天未删全状态攻略按自然日聚合：create_time ∈ [start, end)，按 date 升序。 */
    List<AdminDailyCountVO> selectArticleDailyCounts(@Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    /** 未删攻略按 status 分组计数（五态补零由 Service 固定输出）。 */
    List<AdminStatusCountVO> selectArticleStatusCounts();

    /** 热门目的地排行：未删目的地关联的公开攻略（status=2 AND deleted=0）数，articleCount DESC, id ASC。 */
    List<AdminRankItemVO> selectDestinationRank(@Param("limit") int limit);

    /** 热门标签排行：未删标签关联公开攻略的 article_tag 记录数，articleCount DESC, id ASC。 */
    List<AdminRankItemVO> selectTagRank(@Param("limit") int limit);
}