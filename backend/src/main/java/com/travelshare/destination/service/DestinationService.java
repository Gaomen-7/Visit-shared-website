package com.travelshare.destination.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.cache.CacheKeys;
import com.travelshare.cache.CacheService;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.destination.dto.DestinationSaveRequest;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.mapper.DestinationMapper;
import com.travelshare.destination.vo.DestinationDetailVO;
import com.travelshare.destination.vo.DestinationOptionVO;
import com.travelshare.destination.vo.DestinationVO;

@Service
public class DestinationService {

    private final DestinationMapper destinationMapper;
    private final CacheService cacheService;

    public DestinationService(DestinationMapper destinationMapper, CacheService cacheService) {
        this.destinationMapper = destinationMapper;
        this.cacheService = cacheService;
    }

    /** 目的地增/改/删后失效首页热门目的地 + 后台看板图表缓存（P1-3 写后主动失效矩阵）。 */
    private void evictDestinationRelatedCaches() {
        cacheService.evictAfterCommit(CacheKeys.HOME_DESTINATION_HOT, CacheKeys.ADMIN_STATS_CHARTS_7,
                CacheKeys.ADMIN_STATS_CHARTS_30);
    }

    /** 目的地选项列表：sort ASC, id ASC（GDD §0.5）。 */
    public List<DestinationOptionVO> listOptions() {
        return destinationMapper.selectList(Wrappers.<Destination>lambdaQuery()
                        .select(Destination::getId, Destination::getName)
                        .orderByAsc(Destination::getSort)
                        .orderByAsc(Destination::getId))
                .stream()
                .map(d -> new DestinationOptionVO(d.getId(), d.getName()))
                .collect(Collectors.toList());
    }

    public DestinationDetailVO detail(Long id) {
        Destination destination = requireDestination(id);
        return new DestinationDetailVO(destination.getId(), destination.getName(),
                destination.getCoverImg(), destination.getIntro());
    }

    public PageResult<DestinationVO> page(Integer pageNum, Integer pageSize, String keyword) {
        Page<Destination> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        String kw = keyword == null ? null : keyword.trim();
        LambdaQueryWrapper<Destination> query = Wrappers.<Destination>lambdaQuery()
                .like(StringUtils.hasText(kw), Destination::getName, kw)
                .orderByAsc(Destination::getSort)
                .orderByAsc(Destination::getId);
        IPage<DestinationVO> result = destinationMapper.selectPage(page, query).convert(this::toVO);
        return PageResult.of(result);
    }

    @Transactional
    public DestinationVO create(DestinationSaveRequest request) {
        String name = normalizeName(request.getName());
        ensureNameUnique(name, null);

        Destination destination = new Destination();
        destination.setName(name);
        destination.setCoverImg(request.getCoverImg());
        destination.setIntro(trimToNull(request.getIntro()));
        destination.setSort(request.getSort() == null ? 0 : request.getSort());
        destinationMapper.insert(destination);
        evictDestinationRelatedCaches();
        return toVO(destination);
    }

    @Transactional
    public DestinationVO update(Long id, DestinationSaveRequest request) {
        Destination destination = requireDestination(id);
        String name = normalizeName(request.getName());
        ensureNameUnique(name, id);

        destination.setName(name);
        destination.setCoverImg(request.getCoverImg());
        destination.setIntro(trimToNull(request.getIntro()));
        destination.setSort(request.getSort() == null ? 0 : request.getSort());
        destinationMapper.updateById(destination);
        evictDestinationRelatedCaches();
        return toVO(destination);
    }

    /**
     * 删除保护（GDD FR-ADMIN-DST-01）：目的地下存在未删除攻略时拒绝删除。
     */
    @Transactional
    public void delete(Long id) {
        requireDestination(id);
        if (destinationMapper.countActiveArticles(id) > 0) {
            throw new BizException(400, "该目的地下存在未删除攻略，请先处理");
        }
        destinationMapper.deleteById(id);
        evictDestinationRelatedCaches();
    }

    private Destination requireDestination(Long id) {
        Destination destination = id == null ? null : destinationMapper.selectById(id);
        if (destination == null) {
            throw new BizException(404, "目的地不存在");
        }
        return destination;
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.length() > 50) {
            throw new BizException(400, "目的地名称长度需为 1-50 个字符");
        }
        return name;
    }

    /** 逻辑删除过滤由 MyBatis-Plus 自动追加 deleted=0，故只在未删除数据中判重。 */
    private void ensureNameUnique(String name, Long excludeId) {
        LambdaQueryWrapper<Destination> query = Wrappers.<Destination>lambdaQuery()
                .eq(Destination::getName, name)
                .ne(excludeId != null, Destination::getId, excludeId);
        if (destinationMapper.selectCount(query) > 0) {
            throw new BizException(400, "目的地名称已存在");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private DestinationVO toVO(Destination destination) {
        return new DestinationVO(destination.getId(), destination.getName(), destination.getCoverImg(),
                destination.getIntro(), destination.getSort(), destination.getCreateTime(),
                destination.getUpdateTime());
    }
}