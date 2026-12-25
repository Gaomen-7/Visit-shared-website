package com.travelshare.cache;

/**
 * 缓存逻辑键常量（实际写入 Redis 时再拼 {@link CacheProperties#getKeyPrefix()}）。
 *
 * <p>只缓存公开 / 汇总的热点数据，严禁缓存个人私有列表（/api/user/**）或带当前用户点赞 / 收藏态的详情。
 */
public final class CacheKeys {

    /** 首页轮播（GET /api/home/carousel）。 */
    public static final String HOME_CAROUSEL = "home:carousel";
    /** 首页热门目的地（GET /api/home/destination/hot）。 */
    public static final String HOME_DESTINATION_HOT = "home:destination:hot";
    /** 首页最新攻略（GET /api/home/article/latest）。 */
    public static final String HOME_ARTICLE_LATEST = "home:article:latest";
    /** 首页热门攻略（GET /api/home/article/hot）。 */
    public static final String HOME_ARTICLE_HOT = "home:article:hot";
    /** 后台看板总览（GET /api/admin/stats/overview）。 */
    public static final String ADMIN_STATS_OVERVIEW = "admin:stats:overview";
    /** 后台看板 7 天图表（GET /api/admin/stats/charts?days=7）。 */
    public static final String ADMIN_STATS_CHARTS_7 = "admin:stats:charts:7";
    /** 后台看板 30 天图表（GET /api/admin/stats/charts?days=30）。 */
    public static final String ADMIN_STATS_CHARTS_30 = "admin:stats:charts:30";

    /** 禁用账号标记键前缀：{@code auth:disabled:{userId}} = "1"。 */
    public static final String AUTH_DISABLED_PREFIX = "auth:disabled:";

    /** 首页攻略两区块（写攻略 / 审核治理 / 上下架后失效）。 */
    public static final String[] HOME_ARTICLES = {HOME_ARTICLE_LATEST, HOME_ARTICLE_HOT};
    /** 后台看板图表两窗口（目的地 / 标签变更后失效）。 */
    public static final String[] ADMIN_STATS_CHARTS = {ADMIN_STATS_CHARTS_7, ADMIN_STATS_CHARTS_30};
    /** 后台看板全部缓存（总览 + 两张图表）。 */
    public static final String[] ADMIN_STATS = {ADMIN_STATS_OVERVIEW, ADMIN_STATS_CHARTS_7, ADMIN_STATS_CHARTS_30};
    /** 攻略内容级变更（发布 / 撤回 / 删除 / 审核 / 上下架 / 浏览 / 互动）影响的缓存集合。 */
    public static final String[] ARTICLE_CONTENT = {HOME_ARTICLE_LATEST, HOME_ARTICLE_HOT, HOME_DESTINATION_HOT,
            ADMIN_STATS_OVERVIEW, ADMIN_STATS_CHARTS_7, ADMIN_STATS_CHARTS_30};

    private CacheKeys() {
    }

    public static String authDisabled(Long userId) {
        return AUTH_DISABLED_PREFIX + userId;
    }
}