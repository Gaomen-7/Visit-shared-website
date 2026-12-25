package com.travelshare.tag.service;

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
import com.travelshare.tag.dto.TagSaveRequest;
import com.travelshare.tag.entity.Tag;
import com.travelshare.tag.mapper.TagMapper;
import com.travelshare.tag.vo.TagOptionVO;
import com.travelshare.tag.vo.TagVO;

@Service
public class TagService {

    private final TagMapper tagMapper;
    private final CacheService cacheService;

    public TagService(TagMapper tagMapper, CacheService cacheService) {
        this.tagMapper = tagMapper;
        this.cacheService = cacheService;
    }

    /** 标签增/改/删后失效后台看板图表缓存（P1-3 写后主动失效矩阵）。 */
    private void evictTagRelatedCaches() {
        cacheService.evictAfterCommit(CacheKeys.ADMIN_STATS_CHARTS);
    }

    /** 标签选项列表：id ASC。 */
    public List<TagOptionVO> listOptions() {
        return tagMapper.selectList(Wrappers.<Tag>lambdaQuery()
                        .select(Tag::getId, Tag::getName)
                        .orderByAsc(Tag::getId))
                .stream()
                .map(t -> new TagOptionVO(t.getId(), t.getName()))
                .collect(Collectors.toList());
    }

    public PageResult<TagVO> page(Integer pageNum, Integer pageSize, String keyword) {
        Page<Tag> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        String kw = keyword == null ? null : keyword.trim();
        LambdaQueryWrapper<Tag> query = Wrappers.<Tag>lambdaQuery()
                .like(StringUtils.hasText(kw), Tag::getName, kw)
                .orderByDesc(Tag::getId);
        IPage<TagVO> result = tagMapper.selectPage(page, query).convert(this::toVO);
        return PageResult.of(result);
    }

    @Transactional
    public TagVO create(TagSaveRequest request) {
        String name = normalizeName(request.getName());
        ensureNameUnique(name, null);

        Tag tag = new Tag();
        tag.setName(name);
        tagMapper.insert(tag);
        evictTagRelatedCaches();
        return toVO(tag);
    }

    @Transactional
    public TagVO update(Long id, TagSaveRequest request) {
        Tag tag = requireTag(id);
        String name = normalizeName(request.getName());
        ensureNameUnique(name, id);

        tag.setName(name);
        tagMapper.updateById(tag);
        evictTagRelatedCaches();
        return toVO(tag);
    }

    /**
     * 逻辑删除标签；不清理 article_tag 历史关联行（HLD §3.2 剪裁 3 / GDD FR-ADMIN-TAG-01）。
     */
    @Transactional
    public void delete(Long id) {
        requireTag(id);
        tagMapper.deleteById(id);
        evictTagRelatedCaches();
    }

    private Tag requireTag(Long id) {
        Tag tag = id == null ? null : tagMapper.selectById(id);
        if (tag == null) {
            throw new BizException(404, "标签不存在");
        }
        return tag;
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.length() > 30) {
            throw new BizException(400, "标签名称长度需为 1-30 个字符");
        }
        return name;
    }

    /** 逻辑删除过滤由 MyBatis-Plus 自动追加 deleted=0；已删同名标签允许重建。 */
    private void ensureNameUnique(String name, Long excludeId) {
        LambdaQueryWrapper<Tag> query = Wrappers.<Tag>lambdaQuery()
                .eq(Tag::getName, name)
                .ne(excludeId != null, Tag::getId, excludeId);
        if (tagMapper.selectCount(query) > 0) {
            throw new BizException(400, "标签名称已存在");
        }
    }

    private TagVO toVO(Tag tag) {
        return new TagVO(tag.getId(), tag.getName(), tag.getCreateTime(), tag.getUpdateTime());
    }
}