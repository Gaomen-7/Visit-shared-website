package com.travelshare.tag.controller;

import javax.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.tag.dto.TagSaveRequest;
import com.travelshare.tag.service.TagService;
import com.travelshare.tag.vo.TagVO;

/** 后台标签管理（ADMIN 档由 JwtInterceptor 统一校验）。 */
@RestController
@RequestMapping("/api/admin/tag")
public class AdminTagController {

    private final TagService tagService;

    public AdminTagController(TagService tagService) {
        this.tagService = tagService;
    }

    @GetMapping("/page")
    public Result<PageResult<TagVO>> page(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.ok(tagService.page(pageNum, pageSize, keyword));
    }

    @PostMapping
    public Result<TagVO> create(@Valid @RequestBody TagSaveRequest request) {
        return Result.ok(tagService.create(request));
    }

    @PutMapping("/{id}")
    public Result<TagVO> update(@PathVariable Long id, @Valid @RequestBody TagSaveRequest request) {
        return Result.ok(tagService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        tagService.delete(id);
        return Result.ok();
    }
}