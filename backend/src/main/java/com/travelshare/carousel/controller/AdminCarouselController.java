package com.travelshare.carousel.controller;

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

import com.travelshare.carousel.dto.CarouselSaveRequest;
import com.travelshare.carousel.dto.CarouselStatusRequest;
import com.travelshare.carousel.service.CarouselService;
import com.travelshare.carousel.vo.CarouselVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/** 后台轮播图管理（ADMIN 档由 JwtInterceptor 统一校验）。 */
@RestController
@RequestMapping("/api/admin/carousel")
public class AdminCarouselController {

    private final CarouselService carouselService;

    public AdminCarouselController(CarouselService carouselService) {
        this.carouselService = carouselService;
    }

    @GetMapping("/page")
    public Result<PageResult<CarouselVO>> page(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) Integer status) {
        return Result.ok(carouselService.page(pageNum, pageSize, status));
    }

    @PostMapping
    public Result<CarouselVO> create(@Valid @RequestBody CarouselSaveRequest request) {
        return Result.ok(carouselService.create(request));
    }

    @PutMapping("/{id}")
    public Result<CarouselVO> update(@PathVariable Long id, @Valid @RequestBody CarouselSaveRequest request) {
        return Result.ok(carouselService.update(id, request));
    }

    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id,
            @Valid @RequestBody CarouselStatusRequest request) {
        carouselService.updateStatus(id, request.getStatus());
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        carouselService.delete(id);
        return Result.ok();
    }
}