package com.travelshare.destination.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.destination.entity.Destination;

@Mapper
public interface DestinationMapper extends BaseMapper<Destination> {

    /**
     * 删除保护：统计该目的地下未删除（deleted=0，不限状态）的攻略数。
     * 只查计数不搬 article 实体，避免 T1 阶段跨模块依赖 article 包。
     */
    @Select("SELECT COUNT(*) FROM article WHERE destination_id = #{id} AND deleted = 0")
    long countActiveArticles(@Param("id") Long id);
}