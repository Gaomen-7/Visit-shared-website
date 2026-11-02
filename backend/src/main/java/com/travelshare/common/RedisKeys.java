package com.travelshare.common;

/**
 * Redis 键命名的唯一收口点（GDD §7.3）：将来新增缓存必须走这里，避免散落字符串撞键。
 *
 * <ul>
 *   <li>{@code auth:token:<标识>}：登录登记，值 = userId，TTL = token 有效期。</li>
 *   <li>{@code auth:tokens:<userId>}：用户级 token 索引（Set，无 TTL，读取时惰性剔除已过期标识）。</li>
 *   <li>{@code blacklist:<标识>}：Token 黑名单，TTL 取该 token 的剩余有效期。</li>
 *   <li>{@code home:hot}：首页热门攻略区块缓存。</li>
 *   <li>{@code stats:<接口名>:<时间范围>}：数据分析六个接口的结果缓存（按接口 + 范围分别存放）。</li>
 * </ul>
 */
public final class RedisKeys {

    public static final String AUTH_TOKEN_PREFIX = "auth:token:";
    public static final String AUTH_TOKENS_PREFIX = "auth:tokens:";
    public static final String BLACKLIST_PREFIX = "blacklist:";
    public static final String HOME_HOT = "home:hot";
    public static final String STATS_PREFIX = "stats:";

    /**
     * 分析接口缓存键：{@code stats:<接口名>:<时间范围>}。
     *
     * <p>范围必须入键——否则切换 7d / 30d 会读到另一个窗口的缓存。
     */
    public static String stats(String api, String range) {
        return STATS_PREFIX + api + ":" + range;
    }

    public static String authToken(String tokenId) {
        return AUTH_TOKEN_PREFIX + tokenId;
    }

    public static String authTokens(Long userId) {
        return AUTH_TOKENS_PREFIX + userId;
    }

    public static String blacklist(String tokenId) {
        return BLACKLIST_PREFIX + tokenId;
    }

    private RedisKeys() {
    }
}
