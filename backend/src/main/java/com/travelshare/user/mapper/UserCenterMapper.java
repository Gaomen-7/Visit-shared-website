package com.travelshare.user.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.user.vo.UserArticleVO;
import com.travelshare.user.vo.UserCommentVO;
import com.travelshare.user.vo.UserRecordVO;

/**
 * 个人中心四列表查询（FR-USER-04 / FR-USER-05，方案 §8.3）。SQL 见 {@code resources/mapper/UserCenterMapper.xml}。
 *
 * <p>可见性口径均在 SQL WHERE / JOIN 中硬编码（GDD §0.6）：
 * <ul>
 *   <li>我的发布：{@code a.user_id = 当前登录用户 AND a.deleted = 0}，五态全量，可按 status 筛选；</li>
 *   <li>我的点赞 / 收藏：JOIN article 只保留 {@code status = 2 AND deleted = 0} 的前台可见攻略；</li>
 *   <li>我的评论：{@code c.deleted = 0} 且所属攻略 {@code status = 2 AND deleted = 0}。</li>
 * </ul>
 * 过滤在分页 SQL 内完成，total 为过滤后条数，无内存过滤与 N+1。
 */
@Mapper
public interface UserCenterMapper {

    /** 我的发布分页：五态全量（排除已逻辑删除），update_time DESC, id DESC；status 可空。 */
    IPage<UserArticleVO> selectMyArticlePage(Page<UserArticleVO> page, @Param("userId") Long userId,
            @Param("status") Integer status);

    /** 我的点赞分页：仅前台可见攻略，记录表 create_time DESC, 记录 id DESC。 */
    IPage<UserRecordVO> selectMyLikePage(Page<UserRecordVO> page, @Param("userId") Long userId);

    /** 我的收藏分页：仅前台可见攻略，记录表 create_time DESC, 记录 id DESC。 */
    IPage<UserRecordVO> selectMyCollectPage(Page<UserRecordVO> page, @Param("userId") Long userId);

    /** 我的评论分页：仅未删评论且所属攻略前台可见，comment.create_time DESC, comment.id DESC。 */
    IPage<UserCommentVO> selectMyCommentPage(Page<UserCommentVO> page, @Param("userId") Long userId);
}