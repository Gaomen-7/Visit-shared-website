package com.travelshare.tag.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.Result;
import com.travelshare.tag.service.TagService;
import com.travelshare.tag.vo.TagOptionVO;

/** 前台标签选项接口（公开档，仅 GET /api/tag/list）。 */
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