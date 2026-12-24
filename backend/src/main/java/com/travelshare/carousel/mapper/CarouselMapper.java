package com.travelshare.carousel.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.carousel.entity.Carousel;

@Mapper
public interface CarouselMapper extends BaseMapper<Carousel> {

    /** 跳转目标存在性校验：未删除的攻略。 */
    @Select("SELECT COUNT(*) FROM article WHERE id = #{id} AND deleted = 0")
    long countActiveArticle(@Param("id") Long id);

    /** 跳转目标存在性校验：未删除的目的地。 */
    @Select("SELECT COUNT(*) FROM destination WHERE id = #{id} AND deleted = 0")
    long countActiveDestination(@Param("id") Long id);
}