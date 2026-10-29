package com.travelshare.tag.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.travelshare.tag.entity.Tag;
import com.travelshare.tag.mapper.TagMapper;
import com.travelshare.tag.vo.TagOptionVO;

/**
 * 标签只读取数：筛选器选项。标签维护归 admin 模块，此处不提供写操作。
 */
@Service
public class TagService {

    private final TagMapper tagMapper;

    public TagService(TagMapper tagMapper) {
        this.tagMapper = tagMapper;
    }

    public List<TagOptionVO> listOptions() {
        return tagMapper.selectList(new LambdaQueryWrapper<Tag>().orderByAsc(Tag::getId))
                .stream()
                .map(tag -> new TagOptionVO(tag.getId(), tag.getName()))
                .collect(Collectors.toList());
    }
}
