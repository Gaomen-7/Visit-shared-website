package com.travelshare.article.service;

/**
 * 前台可见口径的唯一事实源（GDD §0.6）：
 * 一条攻略对游客与注册用户可见，当且仅当 {@code status = 通过 且 deleted = 0}。
 *
 * <p>条件本体只写在 {@code ArticleMapper.xml} 的 {@code frontVisible} 片段里；
 * 列表与详情都把 {@link #APPROVED} 作为状态值传入该片段，本模块不内联第二份条件。
 * 后续聚合页与首页的读路径必须复用同一个片段。
 */
public final class ArticleVisibility {

    /** 攻略五态：0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。 */
    public static final int APPROVED = 2;

    /**
     * 统一「不可见」口径（GDD §0.6）：详情、聚合页等一切读路径命中缺失或不可见时
     * 都用这一句，不区分具体原因，避免用户从前台文案反推内容状态。
     */
    public static final String INVISIBLE_MESSAGE = "内容不存在或不可见";

    private ArticleVisibility() {
    }
}
