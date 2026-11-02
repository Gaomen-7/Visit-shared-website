package com.travelshare.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelshare.admin.mapper.AdminAnalysisMapper;
import com.travelshare.admin.mapper.AdminDashboardMapper;
import com.travelshare.admin.vo.AnalysisActiveHourCellVO;
import com.travelshare.admin.vo.AnalysisActiveHourVO;
import com.travelshare.admin.vo.AnalysisActiveUserVO;
import com.travelshare.admin.vo.AnalysisContentProfileVO;
import com.travelshare.admin.vo.AnalysisDailyCountVO;
import com.travelshare.admin.vo.AnalysisDestinationRankVO;
import com.travelshare.admin.vo.AnalysisInteractionTotalsVO;
import com.travelshare.admin.vo.AnalysisOverviewVO;
import com.travelshare.admin.vo.AnalysisTagCloudVO;
import com.travelshare.admin.vo.AnalysisTopArticlesVO;
import com.travelshare.admin.vo.AnalysisTrendVO;
import com.travelshare.admin.vo.AnalysisUserStatusDistributionVO;
import com.travelshare.admin.vo.ArticleStatusDistributionVO;
import com.travelshare.article.service.ArticleVisibility;
import com.travelshare.common.RedisCache;
import com.travelshare.common.RedisKeys;

/**
 * 数据分析只读聚合（FR-STATS-01，GDD §7.1）。
 *
 * <p>本票落定模块骨架与趋势语义，后续四张维度票在同一 Service 上追加方法：
 * <ul>
 *   <li>时间范围：{@code 7d} / {@code 30d} / {@code all}，缺省 {@code 30d}；非法值 400（{@link AnalysisRange}）。</li>
 *   <li>近 N 天 = 含今天的连续 N 天（今天往前 N-1 天至今天）；「全部」自库内最早记录所在天起。</li>
 *   <li>按天分桶、无数据的天补 0：SQL 只取有数据的天，本层补成连续序列。</li>
 *   <li>发布量口径 = 未删除全状态（五态都计），与看板一致。</li>
 *   <li>用户维度：注册量按 user.create_time 日期分桶（未删除用户）；状态分布与活跃用户 TOP10
 *       为全站累计快照，不随时间范围变化。</li>
 *   <li>互动维度：点赞 / 收藏 / 评论量按各自 create_time 日期分桶（评论剔除已逻辑删）；
 *       互动率 =（点赞 + 收藏 + 评论总数）/ 未删除全状态攻略浏览量总数，分母为 0 记 0。</li>
 * </ul>
 *
 * <p>纯只读：不产生任何写动作，也不走前台详情读路径（不会累加浏览量）。
 *
 * <p>六个接口的结果进 Redis 缓存（FR-CACHE-01）：键 {@code stats:<接口名>:<时间范围>}、
 * TTL 由 {@code app.cache.stats-ttl-seconds} 配置（默认 10 分钟）、JSON 序列化存字符串。
 * 命中直接返回，未命中走聚合后回填；Redis 不可用时 {@link RedisCache} 返回 null，
 * 统一按未命中回源直查库，接口行为与不装 Redis 一致。看板 {@code /api/admin/stats/overview}
 * 不在此列，保持实时。
 */
@Service
@Transactional(readOnly = true)
public class AdminAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AdminAnalysisService.class);

    /** 缓存键里的接口名（与六个 endpoint 一一对应）。 */
    private static final String API_OVERVIEW = "overview";
    private static final String API_TREND = "trend";
    private static final String API_TOP_ARTICLES = "topArticles";
    private static final String API_TAG_CLOUD = "tagCloud";
    private static final String API_DESTINATION_RANK = "destinationRank";
    private static final String API_ACTIVE_HOUR = "activeHour";

    /** 活跃用户榜单条数上限：GDD §7.1 定案 TOP10。 */
    private static final int ACTIVE_USER_LIMIT = 10;

    /** 标签词云条数上限：GDD §7.1 定案 TOP 30。 */
    private static final int TAG_CLOUD_LIMIT = 30;

    /** 目的地热度条数上限：GDD §7.1 定案 TOP 10。 */
    private static final int DESTINATION_LIMIT = 10;

    /** 发布时段热力：一周 7 天 × 一天 24 小时。 */
    private static final int WEEKDAYS = 7;
    private static final int HOURS_PER_DAY = 24;

    private final AdminAnalysisMapper adminAnalysisMapper;
    private final AdminDashboardMapper adminDashboardMapper;
    private final RedisCache redisCache;
    private final ObjectMapper objectMapper;
    private final long statsTtlSeconds;

    public AdminAnalysisService(AdminAnalysisMapper adminAnalysisMapper,
                                AdminDashboardMapper adminDashboardMapper,
                                RedisCache redisCache, ObjectMapper objectMapper,
                                @Value("${app.cache.stats-ttl-seconds:600}") long statsTtlSeconds) {
        this.adminAnalysisMapper = adminAnalysisMapper;
        this.adminDashboardMapper = adminDashboardMapper;
        this.redisCache = redisCache;
        this.objectMapper = objectMapper;
        this.statsTtlSeconds = statsTtlSeconds;
    }

    /**
     * 缓存读写的统一入口：先查 {@code stats:<接口名>:<范围>}，未命中（含 Redis 降级、
     * 缓存内容不可解析）走聚合后回填。序列化失败只跳过回填，不影响本次响应。
     */
    private <T> T cached(String api, AnalysisRange range, Class<T> type, Supplier<T> loader) {
        String key = RedisKeys.stats(api, range.value());
        String cached = redisCache.get(key);
        if (cached != null) {
            try {
                T value = objectMapper.readValue(cached, type);
                if (value != null) {
                    return value;
                }
            } catch (JsonProcessingException e) {
                log.warn("分析缓存不可解析，按未命中处理（{}）：{}", key, e.getMessage());
            }
        }
        T value = loader.get();
        try {
            redisCache.set(key, objectMapper.writeValueAsString(value), statsTtlSeconds);
        } catch (JsonProcessingException e) {
            log.warn("分析缓存序列化失败，跳过回填（{}）：{}", key, e.getMessage());
        }
        return value;
    }

    /** 趋势折线：发布量、注册量、点赞 / 收藏 / 评论量按天连续分桶，无数据的天补 0。 */
    public AnalysisTrendVO trend(String rawRange) {
        AnalysisRange range = AnalysisRange.parse(rawRange);
        return cached(API_TREND, range, AnalysisTrendVO.class, () -> computeTrend(range));
    }

    private AnalysisTrendVO computeTrend(AnalysisRange range) {
        LocalDate today = LocalDate.now();
        LocalDate start = startDate(range, today);
        if (start == null || start.isAfter(today)) {
            return new AnalysisTrendVO(range.value(), List.of(), List.of(), List.of(),
                    List.of(), List.of(), List.of());
        }

        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endExclusive = today.plusDays(1).atStartOfDay();
        Map<String, Long> articleCountsByDay =
                dailyCounts(adminAnalysisMapper.selectArticleDailyCounts(startTime, endExclusive));
        Map<String, Long> userCountsByDay =
                dailyCounts(adminAnalysisMapper.selectUserDailyCounts(startTime, endExclusive));
        Map<String, Long> likeCountsByDay =
                dailyCounts(adminAnalysisMapper.selectLikeDailyCounts(startTime, endExclusive));
        Map<String, Long> collectCountsByDay =
                dailyCounts(adminAnalysisMapper.selectCollectDailyCounts(startTime, endExclusive));
        Map<String, Long> commentCountsByDay =
                dailyCounts(adminAnalysisMapper.selectCommentDailyCounts(startTime, endExclusive));

        List<String> dates = new ArrayList<>();
        List<Long> articleCounts = new ArrayList<>();
        List<Long> userCounts = new ArrayList<>();
        List<Long> likeCounts = new ArrayList<>();
        List<Long> collectCounts = new ArrayList<>();
        List<Long> commentCounts = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(today); date = date.plusDays(1)) {
            String day = date.toString();
            dates.add(day);
            articleCounts.add(articleCountsByDay.getOrDefault(day, 0L));
            userCounts.add(userCountsByDay.getOrDefault(day, 0L));
            likeCounts.add(likeCountsByDay.getOrDefault(day, 0L));
            collectCounts.add(collectCountsByDay.getOrDefault(day, 0L));
            commentCounts.add(commentCountsByDay.getOrDefault(day, 0L));
        }
        return new AnalysisTrendVO(range.value(), dates, articleCounts, userCounts,
                likeCounts, collectCounts, commentCounts);
    }

    /** 把「有天才有行」的稀疏计数转成按天索引的映射，供补 0 序列使用。 */
    private Map<String, Long> dailyCounts(List<AnalysisDailyCountVO> rows) {
        Map<String, Long> countsByDay = new HashMap<>();
        for (AnalysisDailyCountVO row : rows) {
            countsByDay.put(row.getDay(), row.getCount());
        }
        return countsByDay;
    }

    /** 起点：近 N 天 = 今天往前 N-1 天；全部 = 库内最早记录所在天（无记录返回 null）。 */
    private LocalDate startDate(AnalysisRange range, LocalDate today) {
        if (range.isAll()) {
            String earliestDay = adminAnalysisMapper.selectEarliestArticleDay();
            return earliestDay == null ? null : LocalDate.parse(earliestDay);
        }
        return today.minusDays(range.days() - 1L);
    }

    /**
     * 总览：内容维度（攻略总数 + 五态占比）+ 用户维度（状态分布 + 活跃用户 TOP10）+ 互动率。
     *
     * <p>内容维度口径与看板 FR-BOARD-01 完全一致，直接复用看板的取数实现，不写第二份聚合：
     * 未删除全状态（五态都计），因此两者不随时间范围变化，五态之和恒等于总数。
     * 用户维度同为全站累计快照（未删除用户口径），活跃度按四项行为数合计排序。
     * 互动率统计范围同为未删除全状态攻略（三张行为表分子、浏览量分母），也是累计快照。
     * {@code range} 仍按模块语义解析（非法值 400），并在响应里回显本次生效范围。
     */
    public AnalysisOverviewVO overview(String rawRange) {
        AnalysisRange range = AnalysisRange.parse(rawRange);
        return cached(API_OVERVIEW, range, AnalysisOverviewVO.class, () -> computeOverview(range));
    }

    private AnalysisOverviewVO computeOverview(AnalysisRange range) {
        long articleTotal = adminDashboardMapper.countUndeletedArticles();
        ArticleStatusDistributionVO distribution = adminDashboardMapper.selectStatusDistribution();
        AnalysisUserStatusDistributionVO userDistribution =
                adminAnalysisMapper.selectUserStatusDistribution();
        List<AnalysisActiveUserVO> activeUsers =
                adminAnalysisMapper.selectActiveUsers(ACTIVE_USER_LIMIT);
        AnalysisInteractionTotalsVO interactionTotals = adminAnalysisMapper.selectInteractionTotals();
        AnalysisContentProfileVO contentProfile =
                adminAnalysisMapper.selectContentProfileTotals(ArticleVisibility.APPROVED);
        return new AnalysisOverviewVO(range.value(), articleTotal, distribution,
                userDistribution, activeUsers, interactionRate(interactionTotals), contentProfile);
    }

    /**
     * 互动率 =（点赞 + 收藏 + 评论总数）/ 浏览量总数，统计范围为未删除全状态攻略；
     * 分母为 0 时记 0（不返回 NaN / Infinity，避免前端拿到不可渲染的值）。
     */
    private double interactionRate(AnalysisInteractionTotalsVO totals) {
        long interactions = totals.getLikeTotal() + totals.getCollectTotal() + totals.getCommentTotal();
        long views = totals.getViewTotal();
        return views == 0L ? 0D : (double) interactions / views;
    }

    /**
     * 热门攻略 TOP10：仅前台可见，按最热公式排序（含并列破缺），并受所选时间范围筛选。
     *
     * <p>复用看板同一份取数实现（可见性条件即 {@code ArticleMapper.frontVisible} 片段），
     * 仅在时间窗上增量：近 N 天按攻略 create_time 落在「今天往前 N-1 天 00:00 起至明天 00:00 前」，
     * 「全部」不设时间窗（与看板同一口径）。
     */
    public AnalysisTopArticlesVO topArticles(String rawRange) {
        AnalysisRange range = AnalysisRange.parse(rawRange);
        return cached(API_TOP_ARTICLES, range, AnalysisTopArticlesVO.class,
                () -> computeTopArticles(range));
    }

    private AnalysisTopArticlesVO computeTopArticles(AnalysisRange range) {
        LocalDate today = LocalDate.now();
        LocalDateTime start = null;
        LocalDateTime endExclusive = null;
        if (!range.isAll()) {
            start = today.minusDays(range.days() - 1L).atStartOfDay();
            endExclusive = today.plusDays(1).atStartOfDay();
        }
        return new AnalysisTopArticlesVO(range.value(),
                adminDashboardMapper.selectTopArticles(ArticleVisibility.APPROVED, start, endExclusive));
    }

    /**
     * 标签词云：article_tag ⋈ tag 的分组计数（标签未逻辑删），仅前台可见攻略参与计数，
     * 按次数 DESC、并列 tag_id ASC，取 TOP 30。累计快照，不随时间范围变化。
     */
    public AnalysisTagCloudVO tagCloud(String rawRange) {
        AnalysisRange range = AnalysisRange.parse(rawRange);
        return cached(API_TAG_CLOUD, range, AnalysisTagCloudVO.class, () -> computeTagCloud(range));
    }

    private AnalysisTagCloudVO computeTagCloud(AnalysisRange range) {
        return new AnalysisTagCloudVO(range.value(),
                adminAnalysisMapper.selectTagCounts(TAG_CLOUD_LIMIT, ArticleVisibility.APPROVED));
    }

    /**
     * 目的地热度：仅前台可见攻略按 destination_id 计数 DESC、并列 destination_id ASC，取 TOP 10。
     * 累计快照，不随时间范围变化。
     */
    public AnalysisDestinationRankVO destinationRank(String rawRange) {
        AnalysisRange range = AnalysisRange.parse(rawRange);
        return cached(API_DESTINATION_RANK, range, AnalysisDestinationRankVO.class,
                () -> computeDestinationRank(range));
    }

    private AnalysisDestinationRankVO computeDestinationRank(AnalysisRange range) {
        return new AnalysisDestinationRankVO(range.value(),
                adminAnalysisMapper.selectDestinationCounts(DESTINATION_LIMIT, ArticleVisibility.APPROVED));
    }

    /**
     * 发布时段热力：前台可见攻略 create_time 的「周几 × 小时」7×24 交叉计数，受所选时间范围约束。
     *
     * <p>SQL 只返回有数据的格子；本层补 0 成完整 168 格，前端可直接铺满热力图。
     * 时间窗语义与趋势一致：近 N 天含今天，「全部」自库内最早记录所在天起。
     */
    public AnalysisActiveHourVO activeHour(String rawRange) {
        AnalysisRange range = AnalysisRange.parse(rawRange);
        return cached(API_ACTIVE_HOUR, range, AnalysisActiveHourVO.class,
                () -> computeActiveHour(range));
    }

    private AnalysisActiveHourVO computeActiveHour(AnalysisRange range) {
        List<Integer> weekdays = new ArrayList<>();
        for (int weekday = 0; weekday < WEEKDAYS; weekday++) {
            weekdays.add(weekday);
        }
        List<Integer> hours = new ArrayList<>();
        for (int hour = 0; hour < HOURS_PER_DAY; hour++) {
            hours.add(hour);
        }

        LocalDate today = LocalDate.now();
        LocalDate start = startDate(range, today);
        if (start == null || start.isAfter(today)) {
            return new AnalysisActiveHourVO(range.value(), weekdays, hours, zeroCells());
        }

        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endExclusive = today.plusDays(1).atStartOfDay();
        Map<Integer, Long> countsByCell = new HashMap<>();
        for (AnalysisActiveHourCellVO row : adminAnalysisMapper.selectActiveHourCounts(
                startTime, endExclusive, ArticleVisibility.APPROVED)) {
            countsByCell.put(row.getWeekday() * HOURS_PER_DAY + row.getHour(), row.getCount());
        }

        List<AnalysisActiveHourCellVO> cells = new ArrayList<>(WEEKDAYS * HOURS_PER_DAY);
        for (int weekday = 0; weekday < WEEKDAYS; weekday++) {
            for (int hour = 0; hour < HOURS_PER_DAY; hour++) {
                cells.add(new AnalysisActiveHourCellVO(weekday, hour,
                        countsByCell.getOrDefault(weekday * HOURS_PER_DAY + hour, 0L)));
            }
        }
        return new AnalysisActiveHourVO(range.value(), weekdays, hours, cells);
    }

    /** 无数据时仍返回完整 7×24 全 0 格，避免前端拿到 null / 空轴。 */
    private List<AnalysisActiveHourCellVO> zeroCells() {
        List<AnalysisActiveHourCellVO> cells = new ArrayList<>(WEEKDAYS * HOURS_PER_DAY);
        for (int weekday = 0; weekday < WEEKDAYS; weekday++) {
            for (int hour = 0; hour < HOURS_PER_DAY; hour++) {
                cells.add(new AnalysisActiveHourCellVO(weekday, hour, 0L));
            }
        }
        return cells;
    }
}
