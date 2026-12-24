package com.travelshare.interact.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.interact.entity.Comment;
import com.travelshare.interact.vo.CommentVO;

@Mapper
public interface CommentMapper extends BaseMapper<Comment> {

    /**
     * 条件逻辑删除（FR-ACT-04）：仅本人、未删行置 deleted = 1；affected == 0 表示已被并发删除或非本人，
     * 由业务层翻译为冲突 / 404，保证同一评论只会扣减一次 comment_count。
     */
    @Update("UPDATE comment SET deleted = 1, update_time = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND deleted = 0")
    int logicDeleteByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 公开评论分页（FR-ACT-03 / FR-ACT-04）：仅未删评论，create_time 正序、并列 id 正序保证分页稳定；
     * 一条 SQL JOIN user 带出评论者昵称 / 头像（不查密码等敏感列）。
     */
    @Select("SELECT c.id, c.article_id, c.user_id AS author_id, u.nickname AS author_nickname, "
            + "u.avatar AS author_avatar, c.content, c.create_time "
            + "FROM comment c LEFT JOIN `user` u ON u.id = c.user_id "
            + "WHERE c.article_id = #{articleId} AND c.deleted = 0 "
            + "ORDER BY c.create_time ASC, c.id ASC")
    IPage<CommentVO> selectVisiblePage(Page<CommentVO> page, @Param("articleId") Long articleId);
}