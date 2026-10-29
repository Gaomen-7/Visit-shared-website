package com.travelshare.destination.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.travelshare.common.BizException;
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

    public DestinationService(DestinationMapper destinationMapper) {
        this.destinationMapper = destinationMapper;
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
}
