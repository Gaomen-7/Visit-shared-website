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

import com.travelshare.admin.dto.TagNameRequest;
import com.travelshare.admin.service.AdminTagService;
import com.travelshare.admin.vo.AdminTagVO;
import com.travelshare.common.Result;

/**
 * 后台标签管理接口（ADMIN 档）：全量列表、新增、改名、逻辑删（AD3）。
 */
@RestController
@RequestMapping("/api/admin/tag")
public class AdminTagController {

    private final AdminTagService adminTagService;

    public AdminTagController(AdminTagService adminTagService) {
        this.adminTagService = adminTagService;
    }

    @GetMapping("/list")
    public Result<List<AdminTagVO>> list() {
        return Result.ok(adminTagService.list());
    }

    @PostMapping
    public Result<AdminTagVO> create(@RequestBody TagNameRequest request) {
        return Result.ok(adminTagService.create(request.getName()));
    }

    @PutMapping("/{id}")
    public Result<AdminTagVO> rename(@PathVariable Long id, @RequestBody TagNameRequest request) {
        return Result.ok(adminTagService.rename(id, request.getName()));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminTagService.delete(id);
        return Result.ok();
    }
}
