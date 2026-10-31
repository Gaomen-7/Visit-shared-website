package com.travelshare.destination.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.travelshare.article.dto.ArticlePageQuery;
import com.travelshare.article.service.ArticleService;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.mapper.DestinationMapper;
import com.travelshare.destination.vo.DestinationDetailVO;
import com.travelshare.destination.vo.DestinationOptionVO;

/**
 * 目的地只读取数。排序口径取自 GDD §0.5：选项列表 sort ASC、并列 id ASC。
 */
@Service
public class DestinationService {

    private final DestinationMapper destinationMapper;
    private final ArticleService articleService;

    public DestinationService(DestinationMapper destinationMapper, ArticleService articleService) {
        this.destinationMapper = destinationMapper;
        this.articleService = articleService;
    }

    public List<DestinationOptionVO> listOptions() {
        return destinationMapper.selectList(new LambdaQueryWrapper<Destination>()
                        .orderByAsc(Destination::getSort)
                        .orderByAsc(Destination::getId))
                .stream()
                .map(d -> new DestinationOptionVO(d.getId(), d.getName()))
                .collect(Collectors.toList());
    }

    public DestinationDetailVO detail(Long id) {
        Destination destination = destinationMapper.selectById(id);
        if (destination == null) {
            throw new BizException(404, "目的地不存在");
        }
        return new DestinationDetailVO(destination.getId(), destination.getName(),
                destination.getCoverImg(), destination.getIntro());
    }

    /**
     * 聚合页主体：该目的地下的前台可见攻略分页（GDD §4 FR-DST-01）。
     *
     * <p>查询口径不另起炉灶：目的地过滤只是前台攻略列表读路径的一个筛选条件，
     * 这里把 destinationId 填进同一个 {@link ArticlePageQuery} 后交给 {@link ArticleService#page}，
     * 分页归一化、最新/最热排序与 {@code status=通过 且 deleted=0} 可见性片段全部原样复用。
     *
     * <p>404 口径与攻略详情一致（GDD §0.6）：目的地不存在或已逻辑删（{@code @TableLogic} 使
     * {@code selectById} 返回 null）一律「内容不存在或不可见」，不区分具体原因。
     */
    public PageResult<ArticleCardVO> pageArticles(Long id, Integer pageNum, Integer pageSize, String sort) {
        if (destinationMapper.selectById(id) == null) {
            throw new BizException(404, ArticleVisibility.INVISIBLE_MESSAGE);
        }
        ArticlePageQuery query = new ArticlePageQuery();
        query.setPageNum(pageNum);
        query.setPageSize(pageSize);
        query.setSort(sort);
        query.setDestinationId(id);
        return articleService.page(query);
    }
}
