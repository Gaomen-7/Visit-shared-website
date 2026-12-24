package com.travelshare.destination.controller;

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
import com.travelshare.destination.dto.DestinationSaveRequest;
import com.travelshare.destination.service.DestinationService;
import com.travelshare.destination.vo.DestinationVO;

/** 后台目的地管理（ADMIN 档由 JwtInterceptor 统一校验）。 */
@RestController
@RequestMapping("/api/admin/destination")
public class AdminDestinationController {

    private final DestinationService destinationService;

    public AdminDestinationController(DestinationService destinationService) {
        this.destinationService = destinationService;
    }

    @GetMapping("/page")
    public Result<PageResult<DestinationVO>> page(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.ok(destinationService.page(pageNum, pageSize, keyword));
    }

    @PostMapping
    public Result<DestinationVO> create(@Valid @RequestBody DestinationSaveRequest request) {
        return Result.ok(destinationService.create(request));
    }

    @PutMapping("/{id}")
    public Result<DestinationVO> update(@PathVariable Long id,
            @Valid @RequestBody DestinationSaveRequest request) {
        return Result.ok(destinationService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        destinationService.delete(id);
        return Result.ok();
    }
}