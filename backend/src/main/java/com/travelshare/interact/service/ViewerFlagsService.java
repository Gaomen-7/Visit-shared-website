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
 * <p>为什么单独抽这个服务、而不是让攻略读路径直接查两张记录表：互动记录表与它们「是否已互动」的
 * 判断规则属于 interact 模块。攻略读路径只通过本服务的一个布尔边界取标记，不 import interact 的
 * 实体与 mapper，规则变化（例如将来的「已赞但已取消」历史语义）只改这一处。
 *
 * <p>依赖实况（诚实记录，勿照旧注释误解）：interact 依赖 article（计数列与可见性口径），而
 * article 的详情组装又依赖本服务——两者构成包级双向依赖。P0 体量下可以接受：环只经过
 * 「互动标记」这一个点，且没有构造期循环（本服务只依赖 interact 的 mapper，不反向依赖 article）。
 * 若要消除环，方案是把互动标记的填充上移到 interact 侧的详情组装，或把两个布尔下沉到 common。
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
