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

import com.travelshare.admin.dto.DestinationSaveRequest;
import com.travelshare.admin.service.AdminDestinationService;
import com.travelshare.admin.vo.AdminDestinationVO;
import com.travelshare.common.Result;

/**
 * 后台目的地管理接口（ADMIN 档）：全量列表、新增、编辑、带删除保护的逻辑删（DST1）。
 */
@RestController
@RequestMapping("/api/admin/destination")
public class AdminDestinationController {

    private final AdminDestinationService adminDestinationService;

    public AdminDestinationController(AdminDestinationService adminDestinationService) {
        this.adminDestinationService = adminDestinationService;
    }

    @GetMapping("/list")
    public Result<List<AdminDestinationVO>> list() {
        return Result.ok(adminDestinationService.list());
    }

    @PostMapping
    public Result<AdminDestinationVO> create(@RequestBody DestinationSaveRequest request) {
        return Result.ok(adminDestinationService.create(request));
    }

    @PutMapping("/{id}")
    public Result<AdminDestinationVO> update(@PathVariable Long id,
                                             @RequestBody DestinationSaveRequest request) {
        return Result.ok(adminDestinationService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminDestinationService.delete(id);
        return Result.ok();
    }
}
