package com.travelshare.admin.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.admin.vo.AdminArticleListVO;

/**
 * 后台攻略审核与治理 SQL（FR-AUDIT-01）。
 *
 * <p>四条管理端边一律走带期望状态的条件更新（乐观锁守卫，GDD §0.1）：
 * {@code WHERE id = ? AND status = #{expectedStatus} AND deleted = 0}；
 * 只写 status / reject_reason / update_time，绝不触碰四项计数字段（计数解耦）。
 */
@Mapper
public interface AdminArticleMapper {

    /** 后台攻略分页：五态全量、排除 deleted = 1；可按状态 / 关键词 / 目的地筛选。 */
    IPage<AdminArticleListVO> selectAdminPage(Page<AdminArticleListVO> page,
            @Param("status") Integer status,
            @Param("keywordLike") String keywordLike,
            @Param("destinationId") Long destinationId);

    /** 边 ③ 驳回 / 边 ⑥ 下架：条件更新状态并写入 reject_reason（覆盖旧值）。 */
    @Update("UPDATE article SET status = #{newStatus}, reject_reason = #{rejectReason}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{expectedStatus} AND deleted = 0")
    int rejectWithExpectedStatus(@Param("id") Long id,
            @Param("expectedStatus") int expectedStatus,
            @Param("newStatus") int newStatus,
            @Param("rejectReason") String rejectReason);

    /**
     * 边 ② 审核通过 / 边 ⑦ 恢复上架：条件更新状态，不动 reject_reason
     * （GDD §0.1 理由留痕生命周期：仅 draft→pending 置空，驳回/下架写入，其余边不改写理由列）。
     */
    @Update("UPDATE article SET status = #{newStatus}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{expectedStatus} AND deleted = 0")
    int transitWithExpectedStatus(@Param("id") Long id,
            @Param("expectedStatus") int expectedStatus,
            @Param("newStatus") int newStatus);
}