package com.travelshare.admin.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.travelshare.admin.dto.CarouselSaveRequest;
import com.travelshare.admin.vo.AdminCarouselVO;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.carousel.entity.Carousel;
import com.travelshare.carousel.mapper.CarouselMapper;
import com.travelshare.common.BizException;
import com.travelshare.destination.mapper.DestinationMapper;

/**
 * 后台轮播维护（H1，spec 实现定案 #8、#12）：全量列表、新增、编辑（含排序与启停）、逻辑删。
 *
 * <p>口径：
 * <ul>
 *   <li>后台全集：列表不过滤 {@code deleted} 与 {@code status}，停用与已删行都带旗标供溯源。</li>
 *   <li>跳转目标是可执行对象选择器：targetType 只接受 ARTICLE / DESTINATION，
 *       targetId 指向的对象必须仍存在且未逻辑删，否则 400；不存自由文本外链。</li>
 *   <li>删除为逻辑删：行留库，前台启用项随之消失。</li>
 * </ul>
 */
@Service
public class AdminCarouselService {

    private static final String TARGET_ARTICLE = "ARTICLE";
    private static final String TARGET_DESTINATION = "DESTINATION";

    private static final int MAX_IMG_URL_LENGTH = 255;

    private final CarouselMapper carouselMapper;
    private final ArticleMapper articleMapper;
    private final DestinationMapper destinationMapper;

    public AdminCarouselService(CarouselMapper carouselMapper, ArticleMapper articleMapper,
                                DestinationMapper destinationMapper) {
        this.carouselMapper = carouselMapper;
        this.articleMapper = articleMapper;
        this.destinationMapper = destinationMapper;
    }

    /** 全量列表：含停用与已删标注，按 sort ASC、并列 id ASC，行含解析后的目标名称。 */
    public List<AdminCarouselVO> list() {
        return carouselMapper.selectAdminList();
    }

    /** 新增轮播：目标须存在且未逻辑删；status 缺省启用（1），sort 缺省 0。 */
    @Transactional
    public AdminCarouselVO create(CarouselSaveRequest request) {
        String imgUrl = normalizeImgUrl(request.getImgUrl());
        String targetType = normalizeTargetType(request.getTargetType());
        Long targetId = requireTargetId(request.getTargetId());
        requireTargetExists(targetType, targetId);
        int sort = request.getSort() == null ? 0 : request.getSort();
        int status = request.getStatus() == null ? 1 : normalizeStatus(request.getStatus());

        Carousel carousel = new Carousel();
        carousel.setImgUrl(imgUrl);
        carousel.setTargetType(targetType);
        carousel.setTargetId(targetId);
        carousel.setSort(sort);
        carousel.setStatus(status);
        carouselMapper.insert(carousel);
        return carouselMapper.selectAdminById(carousel.getId());
    }

    /**
     * 编辑：轮播须未删；跳转目标变更时重新校验可执行性，目标未变则不再重验
     * （目标后续被下架 / 逻辑删不阻塞停用、排序与换图）。
     * status 缺省保留原值，其余字段整体覆盖。
     */
    @Transactional
    public AdminCarouselVO update(Long id, CarouselSaveRequest request) {
        Carousel existing = requireActiveCarousel(id);
        String imgUrl = normalizeImgUrl(request.getImgUrl());
        String targetType = normalizeTargetType(request.getTargetType());
        Long targetId = requireTargetId(request.getTargetId());
        if (!targetType.equals(existing.getTargetType()) || !targetId.equals(existing.getTargetId())) {
            requireTargetExists(targetType, targetId);
        }
        int sort = request.getSort() == null ? 0 : request.getSort();
        int status = request.getStatus() == null ? existing.getStatus() : normalizeStatus(request.getStatus());

        carouselMapper.update(null, new LambdaUpdateWrapper<Carousel>()
                .eq(Carousel::getId, id)
                .set(Carousel::getImgUrl, imgUrl)
                .set(Carousel::getTargetType, targetType)
                .set(Carousel::getTargetId, targetId)
                .set(Carousel::getSort, sort)
                .set(Carousel::getStatus, status));
        return carouselMapper.selectAdminById(id);
    }

    /** 逻辑删：行留库，前台启用项随之消失；已删再删 / 不存在一律 400。 */
    @Transactional
    public void delete(Long id) {
        requireActiveCarousel(id);
        if (carouselMapper.deleteById(id) == 0) {
            throw new BizException(400, "轮播不存在或已删除");
        }
    }

    private Carousel requireActiveCarousel(Long id) {
        if (id == null) {
            throw new BizException(400, "缺少轮播 id");
        }
        // selectById 走逻辑删过滤：已删轮播在这里即视为不存在。
        Carousel carousel = carouselMapper.selectById(id);
        if (carousel == null) {
            throw new BizException(400, "轮播不存在或已删除");
        }
        return carousel;
    }

    /**
     * 目标可执行性校验：对象须仍存在且未逻辑删（{@code @TableLogic} 使 selectById 过滤已删行）。
     * 目标后续被下架 / 删除不在这里拦截——前台点击由详情页 / 聚合页统一 404 口径兜底。
     */
    private void requireTargetExists(String targetType, Long targetId) {
        boolean exists = TARGET_ARTICLE.equals(targetType)
                ? articleMapper.selectById(targetId) != null
                : destinationMapper.selectById(targetId) != null;
        if (!exists) {
            throw new BizException(400, "跳转目标不存在或已删除");
        }
    }

    private String normalizeTargetType(String targetType) {
        if (targetType == null || targetType.trim().isEmpty()) {
            throw new BizException(400, "跳转目标类型不能为空");
        }
        String trimmed = targetType.trim();
        if (!TARGET_ARTICLE.equals(trimmed) && !TARGET_DESTINATION.equals(trimmed)) {
            throw new BizException(400, "跳转目标类型不合法");
        }
        return trimmed;
    }

    private Long requireTargetId(Long targetId) {
        if (targetId == null) {
            throw new BizException(400, "缺少跳转目标");
        }
        return targetId;
    }

    private int normalizeStatus(Integer status) {
        if (status == null || status < 0 || status > 1) {
            throw new BizException(400, "启用状态只能是 0 或 1");
        }
        return status;
    }

    private String normalizeImgUrl(String imgUrl) {
        if (imgUrl == null) {
            return null;
        }
        String trimmed = imgUrl.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_IMG_URL_LENGTH) {
            throw new BizException(400, "轮播图地址长度不能超过 " + MAX_IMG_URL_LENGTH + " 个字符");
        }
        return trimmed;
    }
}
