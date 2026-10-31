package com.travelshare.destination.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.admin.vo.AdminDestinationVO;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.vo.HomeDestinationVO;

@Mapper
public interface DestinationMapper extends BaseMapper<Destination> {

    /**
     * 后台目的地全量列表（DST1）：后台全集原则——不过滤 {@code deleted}，
     * 已逻辑删除的行也留在列表里并带旗标供溯源，按选项排序口径 sort ASC、并列 id ASC。
     */
    @Select("SELECT id, name, cover_img AS coverImg, intro, sort, deleted,"
            + " create_time AS createTime FROM destination ORDER BY sort ASC, id ASC")
    List<AdminDestinationVO> selectAdminList();

    /**
     * 首页热门目的地（H2，公开档）：按该目的地下前台可见攻略数 DESC、并列 id ASC 取前 6 个；
     * 未删除目的地全部进候选（0 篇不排除、排尾部，不足 6 个返回实际条数）。
     * 可见口径与攻略读路径一致：{@code status = 通过（approvedStatus）且 deleted = 0}。
     */
    @Select("SELECT d.id AS id, d.name AS name, d.cover_img AS coverImg, COUNT(a.id) AS articleCount"
            + " FROM destination d"
            + " LEFT JOIN article a ON a.destination_id = d.id"
            + " AND a.status = #{approvedStatus} AND a.deleted = 0"
            + " WHERE d.deleted = 0"
            + " GROUP BY d.id, d.name, d.cover_img"
            + " ORDER BY articleCount DESC, d.id ASC"
            + " LIMIT 6")
    List<HomeDestinationVO> selectHotDestinations(@Param("approvedStatus") int approvedStatus);
}
