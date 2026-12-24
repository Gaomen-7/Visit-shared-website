package com.travelshare.admin.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.admin.vo.AdminCommentVO;

/** 后台评论治理 SQL（FR-ADMIN-COMMENT-01）。 */
@Mapper
public interface AdminCommentMapper {

    /**
     * 后台评论分页：仅 comment.deleted = 0；JOIN user 带昵称头像，LEFT JOIN article 带攻略标题（不滤 article.deleted，
     * 已逻辑删攻略仍可溯源并由 article_deleted 标注）；排序 create_time DESC, id DESC。
     */
    IPage<AdminCommentVO> selectAdminPage(Page<AdminCommentVO> page,
            @Param("keywordLike") String keywordLike,
            @Param("articleId") Long articleId);

    /** 管理员强制逻辑删除：不限本人，仅未删行置 deleted = 1；affected == 0 表示已被并发删除。 */
    @Update("UPDATE comment SET deleted = 1, update_time = NOW() WHERE id = #{id} AND deleted = 0")
    int logicDeleteById(@Param("id") Long id);
}