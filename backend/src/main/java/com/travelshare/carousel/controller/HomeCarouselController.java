package com.travelshare.carousel.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.carousel.service.CarouselService;
import com.travelshare.carousel.vo.HomeCarouselVO;
import com.travelshare.common.Result;

/** 首页轮播只读接口（公开档，方案 §8.4）。 */
@RestController
@RequestMapping("/api/home")
public class HomeCarouselController {

    private final CarouselService carouselService;

    public HomeCarouselController(CarouselService carouselService) {
        this.carouselService = carouselService;
    }

    @GetMapping("/carousel")
    public Result<List<HomeCarouselVO>> carousel() {
        return Result.ok(carouselService.listEnabled());
    }
}