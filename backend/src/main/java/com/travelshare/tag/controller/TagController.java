package com.travelshare.tag.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.Result;
import com.travelshare.tag.service.TagService;
import com.travelshare.tag.vo.TagOptionVO;

/**
 * 标签只读接口（公开档）：列表筛选器的标签选项。
 *
 * <p>标签的增删改归 admin 模块；本模块只读非删除标签。
 */
@RestController
@RequestMapping("/api/tag")
public class TagController {

    private final TagService tagService;

    public TagController(TagService tagService) {
        this.tagService = tagService;
    }

    @GetMapping("/list")
    public Result<List<TagOptionVO>> list() {
        return Result.ok(tagService.listOptions());
    }
}
