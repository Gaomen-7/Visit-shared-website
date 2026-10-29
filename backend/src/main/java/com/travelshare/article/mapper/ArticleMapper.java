package com.travelshare.article.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.entity.Article;
import com.travelshare.article.vo.ArticleCardVO;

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
}
