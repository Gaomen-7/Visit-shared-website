package com.travelshare.tag.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.tag.entity.Tag;

@Mapper
public interface TagMapper extends BaseMapper<Tag> {
}