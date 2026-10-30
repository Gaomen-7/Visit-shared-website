package com.travelshare.article.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.entity.Article;
import com.travelshare.article.vo.AdminArticleCardVO;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.article.vo.MyArticleCardVO;

@Mapper
public interface ArticleMapper extends BaseMapper<Article> {

    /**
     * 前台可见攻略分页。可见条件由 {@code approvedStatus} 参数与 {@code frontVisible} SQL 片段统一供给，
     * 值来自 {@link com.travelshare.article.service.ArticleVisibility#APPROVED}——列表路径不内联第二份条件。
     */
    IPage<ArticleCardVO> selectCardPage(IPage<ArticleCardVO> page,
                                        @Param("q") ArticlePageQuery query,
                                        @Param("approvedStatus") int approvedStatus);

    /**
     * 详情读路径的前台可见查询：与列表共用同一个 {@code frontVisible} 片段。
     * 返回 null 即「对前台不可见」；作者预览再走状态无关的 {@code selectById}。
     */
    Article selectVisibleById(@Param("id") Long id, @Param("approvedStatus") int approvedStatus);

    /** 详情读路径的浏览量 +1（仅前台可见攻略会走到这里）。 */
    int incrementViewCount(@Param("id") Long id);

    /**
     * 互动计数同步（interact 模块）：{@code delta} 为 +1（产生记录）或 −1（取消/自删）。
     * 只随互动记录增减、与状态机迁移无关（GDD §0.5 计数解耦）；调用方负责与记录行同事务。
     */
    int incrementLikeCount(@Param("id") Long id, @Param("delta") int delta);

    int incrementCollectCount(@Param("id") Long id, @Param("delta") int delta);

    int incrementCommentCount(@Param("id") Long id, @Param("delta") int delta);

    /** 「我的发布」：本人全部非删除攻略，update_time DESC 并列 id DESC。 */
    IPage<MyArticleCardVO> selectMinePage(IPage<MyArticleCardVO> page,
                                         @Param("userId") Long userId,
                                         @Param("status") Integer status);

    /** 后台审核列表：待审 / 通过 / 下架三态共用，deleted = 0 由 SQL 保证。 */
    IPage<AdminArticleCardVO> selectAdminPage(IPage<AdminArticleCardVO> page,
                                              @Param("status") Integer status);

    /** 保存正文侧字段；不触碰 status 与四个互动计数。 */
    int updateContent(@Param("article") Article article);

    /**
     * 状态迁移的唯一执行器：条件更新 {@code WHERE id = ? AND status = 期望值 AND deleted = 0}。
     * 返回值 0 行即乐观锁守卫命中（状态已被并发方改变）。
     */
    int updateStatus(@Param("id") Long id,
                     @Param("fromStatus") int fromStatus,
                     @Param("toStatus") int toStatus,
                     @Param("reason") String reason,
                     @Param("clearReason") boolean clearReason);
}
