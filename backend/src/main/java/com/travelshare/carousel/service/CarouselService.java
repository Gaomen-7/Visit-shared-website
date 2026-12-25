package com.travelshare.carousel.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.carousel.dto.CarouselSaveRequest;
import com.travelshare.carousel.entity.Carousel;
import com.travelshare.carousel.mapper.CarouselMapper;
import com.travelshare.carousel.vo.CarouselVO;
import com.travelshare.carousel.vo.HomeCarouselVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;

@Service
public class CarouselService {

    private static final String TARGET_ARTICLE = "ARTICLE";
    private static final String TARGET_DESTINATION = "DESTINATION";
    private static final int STATUS_ENABLED = 1;

    private final CarouselMapper carouselMapper;
    private final CacheService cacheService;

    public CarouselService(CarouselMapper carouselMapper, CacheService cacheService) {
        this.carouselMapper = carouselMapper;
        this.cacheService = cacheService;
    }

    /**
     * 首页轮播：仅启用且未删除，sort ASC, id ASC；不 LIMIT、不按目标可见性过滤（方案 §8.4 定案）。
     * P1-3：热点缓存 Cache-Aside（key=home:carousel，写后主动失效）。
     */
    public List<HomeCarouselVO> listEnabled() {
        return cacheService.getOrLoad(CacheKeys.HOME_CAROUSEL, new TypeReference<List<HomeCarouselVO>>() {
        }, this::loadEnabledFromDb);
    }

    private List<HomeCarouselVO> loadEnabledFromDb() {
        return carouselMapper.selectList(Wrappers.<Carousel>lambdaQuery()
                        .eq(Carousel::getStatus, STATUS_ENABLED)
                        .orderByAsc(Carousel::getSort)
                        .orderByAsc(Carousel::getId))
                .stream()
                .map(c -> new HomeCarouselVO(c.getImgUrl(), c.getTargetType(), c.getTargetId()))
                .collect(Collectors.toList());
    }

    public PageResult<CarouselVO> page(Integer pageNum, Integer pageSize, Integer status) {
        if (status != null) {
            requireValidStatus(status);
        }
        Page<Carousel> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        LambdaQueryWrapper<Carousel> query = Wrappers.<Carousel>lambdaQuery()
                .eq(status != null, Carousel::getStatus, status)
                .orderByAsc(Carousel::getSort)
                .orderByAsc(Carousel::getId);
        IPage<CarouselVO> result = carouselMapper.selectPage(page, query).convert(this::toVO);
        return PageResult.of(result);
    }

    @Transactional
    public CarouselVO create(CarouselSaveRequest request) {
        Carousel carousel = new Carousel();
        applyRequest(carousel, request);
        carouselMapper.insert(carousel);
        cacheService.evictAfterCommit(CacheKeys.HOME_CAROUSEL);
        return toVO(carousel);
    }

    @Transactional
    public CarouselVO update(Long id, CarouselSaveRequest request) {
        Carousel carousel = requireCarousel(id);
        applyRequest(carousel, request);
        carouselMapper.updateById(carousel);
        cacheService.evictAfterCommit(CacheKeys.HOME_CAROUSEL);
        return toVO(carousel);
    }

    @Transactional
    public void updateStatus(Long id, Integer status) {
        requireValidStatus(status);
        Carousel carousel = requireCarousel(id);
        carousel.setStatus(status);
        carouselMapper.updateById(carousel);
        cacheService.evictAfterCommit(CacheKeys.HOME_CAROUSEL);
    }

    @Transactional
    public void delete(Long id) {
        requireCarousel(id);
        carouselMapper.deleteById(id);
        cacheService.evictAfterCommit(CacheKeys.HOME_CAROUSEL);
    }

    private void applyRequest(Carousel carousel, CarouselSaveRequest request) {
        String targetType = request.getTargetType() == null ? "" : request.getTargetType().trim();
        if (!TARGET_ARTICLE.equals(targetType) && !TARGET_DESTINATION.equals(targetType)) {
            throw new BizException(400, "跳转目标类型仅支持 ARTICLE 或 DESTINATION");
        }
        Long targetId = request.getTargetId();
        if (targetId == null || targetId <= 0) {
            throw new BizException(400, "跳转目标不合法");
        }
        long targetCount = TARGET_ARTICLE.equals(targetType)
                ? carouselMapper.countActiveArticle(targetId)
                : carouselMapper.countActiveDestination(targetId);
        if (targetCount == 0) {
            throw new BizException(400, "跳转目标不存在");
        }
        int status = request.getStatus() == null ? STATUS_ENABLED : request.getStatus();
        requireValidStatus(status);

        carousel.setImgUrl(request.getImgUrl());
        carousel.setTargetType(targetType);
        carousel.setTargetId(targetId);
        carousel.setSort(request.getSort() == null ? 0 : request.getSort());
        carousel.setStatus(status);
    }

    private void requireValidStatus(Integer status) {
        if (status == null || (status != 0 && status != STATUS_ENABLED)) {
            throw new BizException(400, "状态值只能为 0 或 1");
        }
    }

    private Carousel requireCarousel(Long id) {
        Carousel carousel = id == null ? null : carouselMapper.selectById(id);
        if (carousel == null) {
            throw new BizException(404, "轮播项不存在");
        }
        return carousel;
    }

    private CarouselVO toVO(Carousel carousel) {
        return new CarouselVO(carousel.getId(), carousel.getImgUrl(), carousel.getTargetType(),
                carousel.getTargetId(), carousel.getSort(), carousel.getStatus(),
                carousel.getCreateTime(), carousel.getUpdateTime());
    }
}