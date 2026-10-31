package com.travelshare.interact.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.travelshare.admin.vo.AdminCommentCardVO;
import com.travelshare.interact.entity.Comment;
import com.travelshare.interact.vo.CommentVO;

@Mapper
public interface CommentMapper extends BaseMapper<Comment> {

    /**
     * 某篇攻略的可见评论分页：{@code create_time ASC, id ASC} 正序（旧到新，时间同秒时按 id 破缺）。
     * 已删评论由 SQL 的 {@code deleted = 0} 过滤（列表不返回已删评论），
     * 作者昵称与头像经 join user 取。
     */
    IPage<CommentVO> selectPageByArticle(IPage<CommentVO> page, @Param("articleId") Long articleId);

    /**
     * 后台评论巡查分页：包含已逻辑删除的评论与已逻辑删除的攻略（后台全集原则），
     * 行带评论作者昵称/用户名与所属攻略的 id/标题/五态/删除旗标。{@code keyword} 模糊匹配评论内容。
     */
    IPage<AdminCommentCardVO> selectAdminPage(IPage<AdminCommentCardVO> page,
                                              @Param("keyword") String keyword);
}
