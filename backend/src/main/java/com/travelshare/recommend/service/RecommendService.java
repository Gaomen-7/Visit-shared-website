package com.travelshare.recommend.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.article.vo.ArticleCardVO;
import com.travelshare.recommend.mapper.RecommendMapper;

/**
 * 猜你喜欢（FR-REC-01）：从点赞 / 收藏信号推出标签，再按最热公式取候选；无信号时走兜底阶梯。
 *
 * <ul>
 *   <li>信号源是 {@code like_record} + {@code collect_record}（用户有成本的主动选择），
 *       不是浏览量——{@code view_count} 只是计数器，库里没有浏览记录。</li>
 *   <li>信号回看窗口 90 天；信号标签取并集。</li>
 *   <li>兜底阶梯：无信号 → ① 全站热门标签 TOP 3 下的热门攻略 → ② 全站热门攻略 → ③ 空数组（前端不渲染）。</li>
 * </ul>
 */
@Service
public class RecommendService {

    /** 区块固定最多 6 条；命中不足按实际条数返回，不补位。 */
    private static final int MAX_RESULTS = 6;

    /** 信号回看窗口（天）。 */
    private static final int SIGNAL_WINDOW_DAYS = 90;

    /** 兜底第一级取全站热门标签 TOP 3（GDD §7.2）。 */
    private static final int HOT_TAG_LIMIT = 3;

    private final RecommendMapper recommendMapper;

    public RecommendService(RecommendMapper recommendMapper) {
        this.recommendMapper = recommendMapper;
    }

    public List<ArticleCardVO> listForUser(Long userId) {
        Set<Long> signalTagIds = signalTagIds(userId);
        if (!signalTagIds.isEmpty()) {
            // 有信号就只走个性化：命中不足 6 条即按实际条数返回，**不落阶梯**（信号存在时
            // 不该用无信号的兜底内容覆盖）。
            return recommendMapper.selectCardsByTags(userId, new ArrayList<>(signalTagIds),
                    MAX_RESULTS, ArticleVisibility.APPROVED);
        }

        // 兜底第一级：全站热门标签 TOP 3 下的热门攻略。
        // 热门标签数据源无产出（分析模块被砍 / 词云维度未交付）时列表为空——
        // 这里显式降级到第二级，不抛运行时异常。
        List<Long> hotTagIds = recommendMapper.selectHotTagIds(HOT_TAG_LIMIT, ArticleVisibility.APPROVED);
        if (!hotTagIds.isEmpty()) {
            List<ArticleCardVO> byHotTags = recommendMapper.selectCardsByTags(userId, hotTagIds,
                    MAX_RESULTS, ArticleVisibility.APPROVED);
            if (!byHotTags.isEmpty()) {
                return byHotTags;
            }
        }

        // 兜底第二级：全站热门攻略（同样只含前台可见、排除本人已互动）。
        // 仍为空时返回空数组，前端不渲染该区块，其余首页区块不受影响。
        return recommendMapper.selectHotCards(userId, MAX_RESULTS, ArticleVisibility.APPROVED);
    }

    /** 信号采集与候选查询分开：信号为空时可直接走兜底，不必先查候选。 */
    private Set<Long> signalTagIds(Long userId) {
        LocalDateTime since = LocalDateTime.now().minusDays(SIGNAL_WINDOW_DAYS);
        Set<Long> tagIds = new LinkedHashSet<>();
        tagIds.addAll(recommendMapper.selectLikedSignalTagIds(userId, since));
        tagIds.addAll(recommendMapper.selectCollectedSignalTagIds(userId, since));
        return tagIds;
    }
}
