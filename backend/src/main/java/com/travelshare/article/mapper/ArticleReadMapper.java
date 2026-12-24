package com.travelshare.article.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.article.dto.ArticleQuery;
import com.travelshare.article.dto.ArticleTagRow;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.article.vo.ArticleListVO;
import com.travelshare.destination.vo.HotDestinationVO;

/**
 * 攻略读侧查询（FR-ART-02 / 03 / 04、FR-DST-01、FR-HOME-01）。
 *
 * <p>所有列表 / 卡片 / 热门统计 SQL 在 WHERE 中硬编码 {@code status = 2 AND deleted = 0}，
 * 可见性不依赖调用方传参（GDD §0.6）。SQL 见 {@code resources/mapper/ArticleReadMapper.xml}。
 */
@Mapper
public interface ArticleReadMapper {

    /** 攻略列表页：关键词（仅 title + content_text）/ 目的地 / 标签 / 花费区间 + 最新或最热排序。 */
    IPage<ArticleListVO> selectVisiblePage(Page<ArticleListVO> page, @Param("q") ArticleQuery query);

    /** 目的地聚合页卡片分页：仅该目的地下前台可见攻略，最新或最热排序。 */
    IPage<ArticleCardVO> selectVisibleCardPage(Page<ArticleCardVO> page,
            @Param("destinationId") Long destinationId, @Param("hot") boolean hot);

    /** 首页热门 / 最新攻略区块：前台可见攻略按对应排序取前 limit 条。 */
    List<ArticleCardVO> selectHomeCards(@Param("hot") boolean hot, @Param("limit") int limit);

    /** 首页热门目的地：未删目的地按前台可见攻略数 DESC、id ASC 取前 limit 个（0 篇不排除）。 */
    List<HotDestinationVO> selectHotDestinations(@Param("limit") int limit);

    /** 详情行（含已逻辑删除过滤、作者与目的地基础信息）；标签 / 互动态由 Service 装配。 */
    ArticleDetailVO selectDetailById(@Param("id") Long id);

    /** 批量取攻略的有效标签（JOIN tag.deleted = 0：已逻辑删标签不出现在详情与展示中）。 */
    List<ArticleTagRow> selectActiveTagsByArticleIds(@Param("articleIds") List<Long> articleIds);

    /** 浏览量原子自增（仅通过态未删行）；有意保持 update_time 不变，避免浏览行为扰动「我的发布」排序。 */
    int increaseViewCount(@Param("id") Long id);

    Integer selectViewCount(@Param("id") Long id);

    int countLikeRecord(@Param("userId") Long userId, @Param("articleId") Long articleId);

    int countCollectRecord(@Param("userId") Long userId, @Param("articleId") Long articleId);
}