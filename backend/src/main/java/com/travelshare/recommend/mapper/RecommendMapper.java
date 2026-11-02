package com.travelshare.recommend.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.travelshare.article.vo.ArticleCardVO;

/**
 * 猜你喜欢的只读取数（FR-REC-01）。信号查询与候选查询分开：
 * 信号为空时 Service 直接走兜底阶梯，不必先查候选。
 *
 * <p>候选查询的可见性条件来自 {@code ArticleMapper.xml} 的 {@code frontVisible} 片段
 * （跨命名空间 include），推荐模块不内联第二份——推荐是最容易泄露未过审内容的地方。
 */
@Mapper
public interface RecommendMapper {

    /** 点赞信号标签：最近窗口内点赞过的攻略的标签并集（标签未逻辑删）。 */
    List<Long> selectLikedSignalTagIds(@Param("userId") Long userId,
                                       @Param("since") LocalDateTime since);

    /** 收藏信号标签：口径同上，信号源为 collect_record。 */
    List<Long> selectCollectedSignalTagIds(@Param("userId") Long userId,
                                           @Param("since") LocalDateTime since);

    /**
     * 全站热门标签 TOP N：口径与数据分析模块的标签计数一致
     * （article_tag ⋈ tag 分组计数，标签未逻辑删，只算前台可见攻略）。
     * 返回空列表即「热门标签数据源无产出」——兜底阶梯显式降级到全站热门。
     */
    List<Long> selectHotTagIds(@Param("limit") int limit,
                               @Param("approvedStatus") int approvedStatus);

    /**
     * 带指定标签的候选攻略：前台可见 + 排除本人已互动（查询层 NOT EXISTS）+ 最热公式排序。
     * 有信号与兜底第一级共用这一条查询，只换标签集合。
     */
    List<ArticleCardVO> selectCardsByTags(@Param("userId") Long userId,
                                          @Param("tagIds") List<Long> tagIds,
                                          @Param("limit") int limit,
                                          @Param("approvedStatus") int approvedStatus);

    /** 兜底第二级：全站热门攻略，同样只含前台可见、排除本人已互动。 */
    List<ArticleCardVO> selectHotCards(@Param("userId") Long userId,
                                       @Param("limit") int limit,
                                       @Param("approvedStatus") int approvedStatus);
}
