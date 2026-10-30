package com.travelshare.account.record.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.travelshare.account.record.vo.CollectRecordVO;
import com.travelshare.account.record.vo.CommentRecordVO;
import com.travelshare.account.record.vo.LikeRecordVO;

/**
 * 个人中心三列表的读路径（A6 半边）：收藏 / 点赞 / 评论记录三个独立分页查询。
 *
 * <p>三条查询都 INNER JOIN article，并复用前台可见口径
 * {@code article.status = approvedStatus AND article.deleted = 0}
 * （与 {@code ArticleMapper.xml} 的 frontVisible 同语义；跨 namespace 的 include 不通用，故在此重写一份，
 * 状态值同样由调用方传入 {@link com.travelshare.article.service.ArticleVisibility#APPROVED}）。
 * 评论记录另加 {@code comment.deleted = 0} 过滤已自删评论。
 */
@Mapper
public interface UserRecordMapper {

    /** 我的收藏：按记录时间 DESC、并列记录 id DESC；被下架 / 驳回 / 逻辑删的攻略不出现。 */
    IPage<CollectRecordVO> selectCollectPage(IPage<CollectRecordVO> page,
                                             @Param("userId") Long userId,
                                             @Param("approvedStatus") int approvedStatus);

    /** 我的点赞：排序与可见性口径同收藏。 */
    IPage<LikeRecordVO> selectLikePage(IPage<LikeRecordVO> page,
                                       @Param("userId") Long userId,
                                       @Param("approvedStatus") int approvedStatus);

    /** 评论记录：本人未删评论，且所属攻略前台可见；按评论时间 DESC、并列评论 id DESC。 */
    IPage<CommentRecordVO> selectCommentPage(IPage<CommentRecordVO> page,
                                             @Param("userId") Long userId,
                                             @Param("approvedStatus") int approvedStatus);
}
