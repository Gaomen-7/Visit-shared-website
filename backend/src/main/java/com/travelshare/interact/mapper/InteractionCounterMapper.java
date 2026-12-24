package com.travelshare.interact.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.travelshare.interact.dto.ArticleCounts;

/**
 * article 表互动计数的原子增减（FR-ACT-01~04 / GDD §0.1 计数解耦）。
 *
 * <p>全部使用 {@code col = col ± 1} 的原子 SQL，不在内存读改写，避免并发丢数；
 * 显式写 {@code update_time = update_time}，防止 MySQL ON UPDATE CURRENT_TIMESTAMP 把互动行为写进攻略更新时间
 * （「我的发布」按 update_time 排序，不应被点赞 / 收藏 / 评论扰动）。
 *
 * <p>扣减统一 {@code GREATEST(CAST(col AS SIGNED) - 1, 0)}：避免 INT UNSIGNED 在 0 上减 1 触发
 * 1690 越界错误，同时保证计数永不为负。
 */
@Mapper
public interface InteractionCounterMapper {

    @Update("UPDATE article SET like_count = like_count + 1, update_time = update_time "
            + "WHERE id = #{articleId} AND status = 2 AND deleted = 0")
    int increaseLikeCount(@Param("articleId") Long articleId);

    @Update("UPDATE article SET like_count = GREATEST(CAST(like_count AS SIGNED) - 1, 0), "
            + "update_time = update_time WHERE id = #{articleId} AND status = 2 AND deleted = 0")
    int decreaseLikeCount(@Param("articleId") Long articleId);

    @Update("UPDATE article SET collect_count = collect_count + 1, update_time = update_time "
            + "WHERE id = #{articleId} AND status = 2 AND deleted = 0")
    int increaseCollectCount(@Param("articleId") Long articleId);

    @Update("UPDATE article SET collect_count = GREATEST(CAST(collect_count AS SIGNED) - 1, 0), "
            + "update_time = update_time WHERE id = #{articleId} AND status = 2 AND deleted = 0")
    int decreaseCollectCount(@Param("articleId") Long articleId);

    @Update("UPDATE article SET comment_count = comment_count + 1, update_time = update_time "
            + "WHERE id = #{articleId} AND status = 2 AND deleted = 0")
    int increaseCommentCount(@Param("articleId") Long articleId);

    /** 删评扣减不限攻略状态：评论存在即可按「恒等可见评论数」回退计数（GDD FR-ADMIN-COMMENT-01 / FR-ACT-04）。 */
    @Update("UPDATE article SET comment_count = GREATEST(CAST(comment_count AS SIGNED) - 1, 0), "
            + "update_time = update_time WHERE id = #{articleId}")
    int decreaseCommentCount(@Param("articleId") Long articleId);

    @Select("SELECT like_count, collect_count, comment_count FROM article WHERE id = #{articleId}")
    ArticleCounts selectCounts(@Param("articleId") Long articleId);
}