package com.travelshare.destination.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.destination.entity.Destination;

@Mapper
public interface DestinationMapper extends BaseMapper<Destination> {
}
