package com.travelshare.carousel.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.admin.vo.AdminCarouselVO;
import com.travelshare.carousel.entity.Carousel;
import com.travelshare.destination.vo.HomeCarouselVO;

@Mapper
public interface CarouselMapper extends BaseMapper<Carousel> {

    /** 后台全量行（含停用与已删标注），带解析后的跳转目标名称；按 sort ASC、并列 id ASC。 */
    String ADMIN_ROW = "SELECT c.id AS id, c.img_url AS imgUrl, c.target_type AS targetType,"
            + " c.target_id AS targetId,"
            + " CASE c.target_type WHEN 'ARTICLE' THEN a.title"
            + " WHEN 'DESTINATION' THEN d.name END AS targetName,"
            + " c.sort AS sort, c.status AS status, c.deleted AS deleted,"
            + " c.create_time AS createTime, c.update_time AS updateTime"
            + " FROM carousel c"
            + " LEFT JOIN article a ON c.target_type = 'ARTICLE' AND a.id = c.target_id"
            + " LEFT JOIN destination d ON c.target_type = 'DESTINATION' AND d.id = c.target_id";

    /**
     * 后台轮播全量列表（H1）：后台全集原则——不过滤 {@code deleted} 与 {@code status}，
     * 停用与已逻辑删除的行都留在列表里并带旗标供溯源；目标名称用 LEFT JOIN 解析，
     * 目标后续被删也仍可读出名称（不按目标可见性过滤）。
     */
    @Select(ADMIN_ROW + " ORDER BY c.sort ASC, c.id ASC")
    List<AdminCarouselVO> selectAdminList();

    /** 单行查询：新增 / 编辑的响应复用同一份 SELECT，保证与列表行形态一致。 */
    @Select(ADMIN_ROW + " WHERE c.id = #{id}")
    AdminCarouselVO selectAdminById(@Param("id") Long id);

    /**
     * 首页轮播（H2，公开档）：只取启用（status = 1）且未逻辑删的行，按 sort ASC、并列 id ASC；
     * 不设条数上限——条数由后台配置控制，不按目标可见性过滤（目标下架/删除后由落点页统一 404 兜底）。
     */
    @Select("SELECT c.img_url AS imgUrl, c.target_type AS targetType, c.target_id AS targetId"
            + " FROM carousel c WHERE c.status = 1 AND c.deleted = 0"
            + " ORDER BY c.sort ASC, c.id ASC")
    List<HomeCarouselVO> selectHomeList();
}
