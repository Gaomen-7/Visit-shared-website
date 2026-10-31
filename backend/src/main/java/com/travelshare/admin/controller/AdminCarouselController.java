package com.travelshare.admin.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.dto.CarouselSaveRequest;
import com.travelshare.admin.service.AdminCarouselService;
import com.travelshare.admin.vo.AdminCarouselVO;
import com.travelshare.common.Result;

/**
 * 后台轮播管理接口（ADMIN 档）：全量列表、新增、编辑（含排序与启停）、逻辑删（H1）。
 */
@RestController
@RequestMapping("/api/admin/carousel")
public class AdminCarouselController {

    private final AdminCarouselService adminCarouselService;

    public AdminCarouselController(AdminCarouselService adminCarouselService) {
        this.adminCarouselService = adminCarouselService;
    }

    @GetMapping("/list")
    public Result<List<AdminCarouselVO>> list() {
        return Result.ok(adminCarouselService.list());
    }

    @PostMapping
    public Result<AdminCarouselVO> create(@RequestBody CarouselSaveRequest request) {
        return Result.ok(adminCarouselService.create(request));
    }

    @PutMapping("/{id}")
    public Result<AdminCarouselVO> update(@PathVariable Long id,
                                          @RequestBody CarouselSaveRequest request) {
        return Result.ok(adminCarouselService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminCarouselService.delete(id);
        return Result.ok();
    }
}
