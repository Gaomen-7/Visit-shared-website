package com.travelshare.destination.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.Result;
import com.travelshare.destination.service.DestinationService;
import com.travelshare.destination.vo.DestinationDetailVO;
import com.travelshare.destination.vo.DestinationOptionVO;

/**
 * 目的地只读接口（公开档）：选项列表与简介取数。
 * 目的地聚合页与后台 CRUD 归 DST1 模块，不在本模块范围。
 */
@RestController
@RequestMapping("/api/destination")
public class DestinationController {

    private final DestinationService destinationService;

    public DestinationController(DestinationService destinationService) {
        this.destinationService = destinationService;
    }

    @GetMapping("/list")
    public Result<List<DestinationOptionVO>> list() {
        return Result.ok(destinationService.listOptions());
    }

    @GetMapping("/{id}")
    public Result<DestinationDetailVO> detail(@PathVariable Long id) {
        return Result.ok(destinationService.detail(id));
    }
}
