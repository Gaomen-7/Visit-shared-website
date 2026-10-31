package com.travelshare.destination.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.destination.service.DestinationService;
import com.travelshare.destination.vo.DestinationDetailVO;
import com.travelshare.destination.vo.DestinationOptionVO;

/**
 * 目的地只读接口（公开档）：选项列表、简介取数与聚合页攻略分页。
 * 后台 CRUD 归 DST1 管理面（/api/admin/destination），不在本控制器范围。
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

    /**
     * 聚合页主体：该目的地下的前台可见攻略分页（公开档）。
     * 参数归一化与排序口径由攻略读路径统一供给，本控制器只做绑定。
     */
    @GetMapping("/{id}/article/page")
    public Result<PageResult<ArticleCardVO>> articles(@PathVariable Long id,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String sort) {
        return Result.ok(destinationService.pageArticles(id, pageNum, pageSize, sort));
    }
}
