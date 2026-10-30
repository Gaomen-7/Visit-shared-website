package com.travelshare.interact.service;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.travelshare.interact.entity.CollectRecord;
import com.travelshare.interact.entity.LikeRecord;
import com.travelshare.interact.mapper.CollectRecordMapper;
import com.travelshare.interact.mapper.LikeRecordMapper;

/**
 * 详情页互动标记（liked / collected）的提供方。
 *
 * <p>放在 interact 侧而不是 article 侧：依赖方向按 HLD §2.2 是 interact → article，攻略读路径
 * 只依赖本服务取两个布尔，不反向 import interact 的实体与 mapper（article 包脱离 interact 仍可编译）。
 *
 * <p>两个标记只在公开详情路径、且请求带有效 Token 时才可能为 true；游客与无效 Token 恒 false
 * （不新增独立「是否已赞」端点，见方案 §8.2）。
 */
@Service
public class ViewerFlagsService {

    private final LikeRecordMapper likeRecordMapper;
    private final CollectRecordMapper collectRecordMapper;

    public ViewerFlagsService(LikeRecordMapper likeRecordMapper, CollectRecordMapper collectRecordMapper) {
        this.likeRecordMapper = likeRecordMapper;
        this.collectRecordMapper = collectRecordMapper;
    }

    /** 是否已点赞；{@code userId} 为 null（游客）时恒 false。 */
    public boolean liked(Long userId, Long articleId) {
        if (userId == null) {
            return false;
        }
        return likeRecordMapper.selectOne(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getUserId, userId)
                .eq(LikeRecord::getArticleId, articleId)) != null;
    }

    /** 是否已收藏；{@code userId} 为 null（游客）时恒 false。 */
    public boolean collected(Long userId, Long articleId) {
        if (userId == null) {
            return false;
        }
        return collectRecordMapper.selectOne(new LambdaQueryWrapper<CollectRecord>()
                .eq(CollectRecord::getUserId, userId)
                .eq(CollectRecord::getArticleId, articleId)) != null;
    }
}
