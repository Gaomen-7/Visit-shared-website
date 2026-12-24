package com.travelshare.article.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.article.entity.Article;

@Mapper
public interface ArticleMapper extends BaseMapper<Article> {

    /**
     * 带期望状态条件的内容更新（乐观锁守卫，GDD §0.1）：
     * 仅当 id/user_id 匹配、当前 status 等于 expectedStatus 且未删除时更新内容字段并把 status 置为 newStatus。
     *
     * <p>有意不修改 reject_reason（留痕仅在 draft→pending 时置空）与四项计数字段（计数只随互动记录增减）。
     * affected == 0 表示状态已被并发操作改变，由业务层翻译为 400「内容状态已变更，请刷新后重试」。
     */
    @Update("UPDATE article SET destination_id = #{destinationId,jdbcType=BIGINT}, title = #{title}, "
            + "content = #{content}, content_text = #{contentText}, cover_img = #{coverImg,jdbcType=VARCHAR}, "
            + "days = #{days,jdbcType=INTEGER}, cost = #{cost,jdbcType=INTEGER}, "
            + "status = #{newStatus}, update_time = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND status = #{expectedStatus} AND deleted = 0")
    int updateContentWithExpectedStatus(@Param("id") Long id,
            @Param("userId") Long userId,
            @Param("destinationId") Long destinationId,
            @Param("title") String title,
            @Param("content") String content,
            @Param("contentText") String contentText,
            @Param("coverImg") String coverImg,
            @Param("days") Integer days,
            @Param("cost") Integer cost,
            @Param("newStatus") int newStatus,
            @Param("expectedStatus") int expectedStatus);

    /**
     * 提交审核迁移（边 ①，也是组合提交的第二步）：仅当 status 与 expectedStatus 一致且未删除、属于该用户时
     * 置 PENDING 并清空 reject_reason（理由留痕生命周期：draft→pending 置空）。
     */
    @Update("UPDATE article SET status = 1, reject_reason = NULL, update_time = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND status = #{expectedStatus} AND deleted = 0")
    int submitWithExpectedStatus(@Param("id") Long id,
            @Param("userId") Long userId,
            @Param("expectedStatus") int expectedStatus);

    /**
     * 作者逻辑删除（GDD §0.1 逻辑删除不动状态机）：只置 deleted = 1 并刷新 update_time，
     * 不修改 status 列；带期望状态条件，affected == 0 走乐观锁冲突提示。
     */
    @Update("UPDATE article SET deleted = 1, update_time = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND status = #{expectedStatus} AND deleted = 0")
    int logicDeleteWithExpectedStatus(@Param("id") Long id,
            @Param("userId") Long userId,
            @Param("expectedStatus") int expectedStatus);
}