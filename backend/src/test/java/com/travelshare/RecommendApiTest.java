package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * P1 猜你喜欢（FR-REC-01，登录档 {@code /api/home/article/recommend}）。
 *
 * <p>期望集合一律以 JdbcTemplate 直查库算出（不硬编码常量）；「不出现非前台可见攻略」
 * 用集合否证；兜底阶梯在后续用例中逐级构造场景断言。
 */
class RecommendApiTest extends ArticleTestSupport {

    private static final String PATH = "/api/home/article/recommend";

    // ------------------------------------------------------------ 主体行为

    /** 点赞过标签 A 的攻略 → 推荐含标签 A 的其他可见攻略，且不含被点赞的攻略本身。 */
    @Test
    void likedArticleTagsDriveRecommendation() throws Exception {
        long author = registerUser("rec_like_author");
        long user = registerWithToken("rec_like_user");
        long signal = insertTagged(author, "推荐-点赞信号", 1, 1, 0, 0);
        long candidateA = insertTagged(author, "推荐-标签1-甲", 1, 5, 2, 100);
        long candidateB = insertTagged(author, "推荐-标签1-乙", 1, 3, 1, 50);
        long unrelated = insertTagged(author, "推荐-标签2-无关", 2, 10, 10, 999);

        body(postJson("/api/like/" + signal, null, tokenOf(user)));

        JsonNode data = recommend(tokenOf(user));
        List<Long> ids = articleIds(data);

        assertThat(ids).containsExactlyElementsOf(expectedVisibleTagCards(List.of(1L), user));
        assertThat(ids).contains(candidateA, candidateB).doesNotContain(signal, unrelated);
    }

    /** 收藏过标签 B 的攻略 → 推荐含标签 B 的其他可见攻略（收藏与点赞同权当作信号）。 */
    @Test
    void collectedArticleTagsDriveRecommendation() throws Exception {
        long author = registerUser("rec_collect_author");
        long user = registerWithToken("rec_collect_user");
        long signal = insertTagged(author, "推荐-收藏信号", 2, 0, 0, 0);
        long candidate = insertTagged(author, "推荐-标签2-候选", 2, 4, 1, 30);
        long unrelated = insertTagged(author, "推荐-标签3-无关", 3, 9, 9, 900);

        body(postJson("/api/collect/" + signal, null, tokenOf(user)));

        JsonNode data = recommend(tokenOf(user));
        List<Long> ids = articleIds(data);

        assertThat(ids).containsExactlyElementsOf(expectedVisibleTagCards(List.of(2L), user));
        assertThat(ids).contains(candidate).doesNotContain(signal, unrelated);
    }

    /** 最多 6 条：造 10 条同标签可见攻略 → 返回 6 条，且序列与最热公式一致。 */
    @Test
    void recommendationCapsAtSix() throws Exception {
        long author = registerUser("rec_six_author");
        long user = registerWithToken("rec_six_user");
        long signal = insertTagged(author, "推荐-六条-信号", 3, 0, 0, 0);
        for (int i = 1; i <= 10; i++) {
            insertTagged(author, "推荐-六条-" + i, 3, i + 10, i, i * 10);
        }

        body(postJson("/api/like/" + signal, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).hasSize(6);
        assertThat(ids).containsExactlyElementsOf(expectedVisibleTagCards(List.of(3L), user));
    }

    /** 命中不足不补位：同标签只有 2 条 → 返回 2 条，不含无标签或别标签的热门内容。 */
    @Test
    void recommendationReturnsActualCountWithoutPadding() throws Exception {
        long author = registerUser("rec_short_author");
        long user = registerWithToken("rec_short_user");
        long signal = insertTagged(author, "推荐-不足-信号", 4, 0, 0, 0);
        long onlyA = insertTagged(author, "推荐-不足-甲", 4, 2, 1, 20);
        long onlyB = insertTagged(author, "推荐-不足-乙", 4, 1, 0, 10);
        // 高热但不同标签：如果补位就会出现，用它做否证。
        long hotOtherTag = insertTagged(author, "推荐-不足-高热异标签", 5, 50, 50, 5000);
        long hotNoTag = insertArticle(author, 1L, "推荐-不足-无标签", "正文内容", "正文内容", null,
                3, 1000, APPROVED, null, 0, 9000, 60, 60, 0, "2026-10-01 09:00:00");

        body(postJson("/api/like/" + signal, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).hasSize(2).containsExactly(onlyA, onlyB);
        assertThat(ids).doesNotContain(hotOtherTag, hotNoTag);
    }

    /** 排除本人已点赞：点赞过 X → X 不出现在结果中（即使同标签、热度最高）。 */
    @Test
    void excludesAlreadyLikedArticle() throws Exception {
        long author = registerUser("rec_excl_like_author");
        long user = registerWithToken("rec_excl_like_user");
        long signal = insertTagged(author, "推荐-排除点赞-信号", 6, 0, 0, 0);
        long likedHot = insertTagged(author, "推荐-排除点赞-高热已赞", 6, 80, 80, 8000);
        long candidate = insertTagged(author, "推荐-排除点赞-候选", 6, 1, 0, 10);

        body(postJson("/api/like/" + signal, null, tokenOf(user)));
        body(postJson("/api/like/" + likedHot, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).doesNotContain(likedHot, signal);
        assertThat(ids).contains(candidate);
        assertThat(ids).containsExactlyElementsOf(expectedVisibleTagCards(List.of(6L), user));
    }

    /** 排除本人已收藏：收藏过 Y → Y 不出现在结果中。 */
    @Test
    void excludesAlreadyCollectedArticle() throws Exception {
        long author = registerUser("rec_xcollect_author");
        long user = registerWithToken("rec_xcollect_user");
        long signal = insertTagged(author, "推荐-排除收藏-信号", 7, 0, 0, 0);
        long collectedHot = insertTagged(author, "推荐-排除收藏-高热已藏", 7, 70, 70, 7000);
        long candidate = insertTagged(author, "推荐-排除收藏-候选", 7, 2, 1, 20);

        body(postJson("/api/like/" + signal, null, tokenOf(user)));
        body(postJson("/api/collect/" + collectedHot, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).doesNotContain(collectedHot, signal);
        assertThat(ids).contains(candidate);
        assertThat(ids).containsExactlyElementsOf(expectedVisibleTagCards(List.of(7L), user));
    }

    /** 不含非前台可见：草稿 / 待审 / 驳回 / 下架 / 已删的同标签高热攻略全部不在结果中。 */
    @Test
    void neverLeaksNonVisibleArticles() throws Exception {
        long author = registerUser("rec_invisible_author");
        long user = registerWithToken("rec_invisible_user");
        long signal = insertTagged(author, "推荐-可见性-信号", 8, 0, 0, 0);
        long visibleA = insertTagged(author, "推荐-可见性-甲", 8, 2, 1, 20);
        long visibleB = insertTagged(author, "推荐-可见性-乙", 8, 1, 0, 10);

        List<Long> invisible = new ArrayList<>();
        for (int status : List.of(DRAFT, PENDING, REJECTED, OFF)) {
            invisible.add(insertTaggedWithStatus(author, "推荐-可见性-状态" + status, 8, status, 0));
        }
        invisible.add(insertTaggedWithStatus(author, "推荐-可见性-已删", 8, APPROVED, 1));

        body(postJson("/api/like/" + signal, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).containsExactly(visibleA, visibleB);
        assertThat(ids).doesNotContainAnyElementsOf(invisible).doesNotContain(signal);
    }

    /** 排序按最热公式：结果 id 序列 == JDBC 按最热公式排出的期望序列。 */
    @Test
    void ordersByHotFormula() throws Exception {
        long author = registerUser("rec_order_author");
        long user = registerWithToken("rec_order_user");
        long signal = insertTagged(author, "推荐-排序-信号", 9, 0, 0, 0);
        long low = insertTagged(author, "推荐-排序-低", 9, 1, 0, 100);
        long tieHigherView = insertTagged(author, "推荐-排序-并列高浏览", 9, 3, 3, 900);
        long tieLowerView = insertTagged(author, "推荐-排序-并列低浏览", 9, 3, 3, 100);
        long top = insertTagged(author, "推荐-排序-最高", 9, 50, 40, 0);

        body(postJson("/api/like/" + signal, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).containsExactly(top, tieHigherView, tieLowerView, low);
        assertThat(ids).containsExactlyElementsOf(expectedVisibleTagCards(List.of(9L), user));
    }

    /** 信号变化导致推荐变化：新点赞一篇别标签的攻略 → 推荐集合随之变化。 */
    @Test
    void newSignalChangesRecommendationSet() throws Exception {
        long author = registerUser("rec_change_author");
        long user = registerWithToken("rec_change_user");
        long signalA = insertTagged(author, "推荐-变化-信号A", 10, 0, 0, 0);
        long signalB = insertTagged(author, "推荐-变化-信号B", 1, 0, 0, 0);
        long candidateA = insertTagged(author, "推荐-变化-标签10", 10, 5, 1, 50);
        long candidateB = insertTagged(author, "推荐-变化-标签1", 1, 4, 2, 40);

        body(postJson("/api/like/" + signalA, null, tokenOf(user)));
        List<Long> before = articleIds(recommend(tokenOf(user)));
        assertThat(before).contains(candidateA).doesNotContain(candidateB);

        body(postJson("/api/like/" + signalB, null, tokenOf(user)));
        List<Long> after = articleIds(recommend(tokenOf(user)));

        assertThat(after).contains(candidateA, candidateB);
        assertThat(after).isNotEqualTo(before);
    }

    /** 取消点赞：该标签的信号消失后，之前由它推出的攻略不再被推荐（另一标签信号保留）。 */
    @Test
    void cancelledLikeStopsDrivingRecommendation() throws Exception {
        long author = registerUser("rec_unlike_author");
        long user = registerWithToken("rec_unlike_user");
        long signalA = insertTagged(author, "推荐-取消赞-信号A", 2, 0, 0, 0);
        long signalB = insertTagged(author, "推荐-取消赞-信号B", 3, 0, 0, 0);
        long kept = insertTagged(author, "推荐-取消赞-保留", 3, 3, 1, 30);
        long dropped = insertTagged(author, "推荐-取消赞-消失", 2, 6, 2, 60);

        body(postJson("/api/like/" + signalA, null, tokenOf(user)));
        body(postJson("/api/like/" + signalB, null, tokenOf(user)));
        assertThat(articleIds(recommend(tokenOf(user)))).contains(dropped, kept);

        assertThat(delete("/api/like/" + signalA, tokenOf(user)).getStatusCodeValue()).isEqualTo(200);

        List<Long> after = articleIds(recommend(tokenOf(user)));
        assertThat(after).doesNotContain(dropped).contains(kept);
    }

    /** 取消收藏：同上，用收藏信号。 */
    @Test
    void cancelledCollectStopsDrivingRecommendation() throws Exception {
        long author = registerUser("rec_uncollect_author");
        long user = registerWithToken("rec_uncollect_user");
        long signalA = insertTagged(author, "推荐-取消藏-信号A", 4, 0, 0, 0);
        long signalB = insertTagged(author, "推荐-取消藏-信号B", 5, 0, 0, 0);
        long kept = insertTagged(author, "推荐-取消藏-保留", 5, 3, 1, 30);
        long dropped = insertTagged(author, "推荐-取消藏-消失", 4, 6, 2, 60);

        body(postJson("/api/collect/" + signalA, null, tokenOf(user)));
        body(postJson("/api/collect/" + signalB, null, tokenOf(user)));
        assertThat(articleIds(recommend(tokenOf(user)))).contains(dropped, kept);

        assertThat(delete("/api/collect/" + signalA, tokenOf(user)).getStatusCodeValue()).isEqualTo(200);

        List<Long> after = articleIds(recommend(tokenOf(user)));
        assertThat(after).doesNotContain(dropped).contains(kept);
    }

    /** 90 天窗口：91 天前的点赞记录不作为信号，其标签推不出任何攻略。 */
    @Test
    void signalOlderThanNinetyDaysIsIgnored() throws Exception {
        long author = registerUser("rec_window_author");
        long user = registerWithToken("rec_window_user");
        long stale = insertTagged(author, "推荐-窗口-过期信号", 6, 0, 0, 0);
        long staleTagHot = insertTagged(author, "推荐-窗口-过期标签高热", 6, 90, 90, 9000);
        long live = insertTagged(author, "推荐-窗口-有效信号", 7, 0, 0, 0);
        long liveTagCandidate = insertTagged(author, "推荐-窗口-有效标签候选", 7, 5, 1, 50);

        // 窗口外信号：直接落库并把时间推到 91 天前；有效信号走 HTTP 保持真实写路径。
        jdbc.update("INSERT INTO like_record (user_id, article_id, create_time)"
                + " VALUES (?, ?, DATE_SUB(NOW(), INTERVAL 91 DAY))", user, stale);
        body(postJson("/api/like/" + live, null, tokenOf(user)));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).contains(liveTagCandidate).doesNotContain(staleTagHot, stale);
    }

    // ------------------------------------------------------------ 兜底阶梯

    /** 无信号退到热门标签：结果来自全站热门标签 TOP 3 下的可见热门攻略，不含无标签的热门内容。 */
    @Test
    void userWithoutSignalFallsBackToHotTagArticles() throws Exception {
        long author = registerUser("rec_fb_tag_author");
        long user = registerWithToken("rec_fb_tag_user");
        // 热门标签 TOP3 = 1(3 篇) / 2(2 篇) / 3(1 篇)；标签 4 只有 1 篇，被 TOP3 截断。
        for (int i = 1; i <= 3; i++) {
            insertTagged(author, "兜底-热门标签1-" + i, 1, 2 + i, i, i * 10);
        }
        for (int i = 1; i <= 2; i++) {
            insertTagged(author, "兜底-热门标签2-" + i, 2, 4 + i, i, i * 10);
        }
        insertTagged(author, "兜底-热门标签3-1", 3, 1, 0, 5);
        insertTagged(author, "兜底-热门标签4-1", 4, 1, 0, 5);
        // 无标签但最热：第一级命中时不得用它。
        long untaggedHottest = insertUntagged(author, "兜底-无标签最热", 9, 9, 9000);

        JsonNode data = recommend(tokenOf(user));

        assertThat(data.size()).isEqualTo(6);
        assertThat(articleIds(data)).containsExactlyElementsOf(expectedHotTagFallback(user));
        assertThat(articleIds(data)).doesNotContain(untaggedHottest);
    }

    /** 热门标签数据源无产出（分析模块缺席）→ 显式降级到第二级全站热门，不抛运行时异常。 */
    @Test
    void missingHotTagSourceDegradesToGlobalHot() throws Exception {
        long author = registerUser("rec_fb_notag_author");
        long user = registerWithToken("rec_fb_notag_user");
        long first = insertUntagged(author, "兜底-无标签-甲", 8, 2, 800);
        long second = insertUntagged(author, "兜底-无标签-乙", 3, 1, 300);

        // 库内没有任何 article_tag 行 → 热门标签 TOP3 为空 → 直接退到全站热门。
        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).containsExactly(first, second);
        assertThat(ids).containsExactlyElementsOf(expectedHotCards(user));
    }

    /** 热门标签下没有可用攻略（全被本人历史互动排除）→ 退到全站热门，互动的攻略不出现。 */
    @Test
    void hotTagLevelEmptyAfterExclusionFallsBackToGlobalHot() throws Exception {
        long author = registerUser("rec_fb_excl_author");
        long user = registerWithToken("rec_fb_excl_user");
        long taggedHot = insertTagged(author, "兜底-排除-带标签高热", 5, 50, 50, 5000);
        long untagged = insertUntagged(author, "兜底-排除-无标签候选", 4, 1, 40);

        // 91 天前的点赞：窗口外不算信号，但仍在「本人已互动」排除集内。
        jdbc.update("INSERT INTO like_record (user_id, article_id, create_time)"
                + " VALUES (?, ?, DATE_SUB(NOW(), INTERVAL 91 DAY))", user, taggedHot);

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).containsExactly(untagged);
        assertThat(ids).doesNotContain(taggedHot);
    }

    /** 全站无前台可见攻略 → 空数组（前端据此不渲染该区块），其余首页区块不受影响。 */
    @Test
    void returnsEmptyArrayWhenNoVisibleArticleExists() throws Exception {
        long user = registerWithToken("rec_fb_empty_user");

        JsonNode data = recommend(tokenOf(user));

        assertThat(data.isArray()).isTrue();
        assertThat(data.size()).isZero();
    }

    /** 兜底同样只含前台可见：非前台可见的高热攻略不出现在兜底结果中。 */
    @Test
    void fallbackOnlyContainsVisibleArticles() throws Exception {
        long author = registerUser("rec_fb_vis_author");
        long user = registerWithToken("rec_fb_vis_user");
        long visible = insertTagged(author, "兜底-可见性-可见", 6, 2, 1, 20);

        List<Long> invisible = new ArrayList<>();
        for (int status : List.of(DRAFT, PENDING, REJECTED, OFF)) {
            invisible.add(insertTaggedWithStatus(author, "兜底-可见性-状态" + status, 6, status, 0));
        }
        invisible.add(insertTaggedWithStatus(author, "兜底-可见性-已删", 6, APPROVED, 1));

        List<Long> ids = articleIds(recommend(tokenOf(user)));

        assertThat(ids).containsExactly(visible);
        assertThat(ids).doesNotContainAnyElementsOf(invisible);
    }

    // ------------------------------------------------------------ 鉴权

    /** 游客 401 + 统一信封；USER 与 ADMIN token 均 200。 */
    @Test
    void recommendIsLoginTier() throws Exception {
        assertErrorEnvelope(getWithToken(PATH, null), 401);

        long userId = registerWithToken("rec_auth_user");
        assertThat(getWithToken(PATH, tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);

        ResponseEntity<String> adminResponse = getWithToken(PATH, adminToken());
        assertThat(adminResponse.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(adminResponse).path("data").isArray()).isTrue();
    }

    /** 无副作用：反复请求推荐后，库内各表行数与计数列不变（推荐是纯只读，不累加浏览量）。 */
    @Test
    void repeatedRequestsHaveNoSideEffects() throws Exception {
        long author = registerUser("rec_readonly_author");
        long user = registerWithToken("rec_readonly_user");
        long signal = insertTagged(author, "推荐-只读-信号", 9, 1, 0, 0);
        long candidate = insertTagged(author, "推荐-只读-候选", 9, 7, 3, 700);
        body(postJson("/api/like/" + signal, null, tokenOf(user)));

        String snapshotBefore = snapshot();

        for (int i = 0; i < 3; i++) {
            recommend(tokenOf(user));
        }

        assertThat(snapshot()).isEqualTo(snapshotBefore);
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, candidate))
                .isEqualTo(700);
    }

    // ------------------------------------------------------------ 工具

    private JsonNode recommend(String token) throws Exception {
        ResponseEntity<String> response = getWithToken(PATH, token);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode payload = body(response);
        assertThat(payload.path("code").asInt()).isEqualTo(200);
        return payload.path("data");
    }

    private ResponseEntity<String> delete(String path, String token) {
        return rest.exchange(path, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(token)), String.class);
    }

    /** 前台可见的同标签夹具：标签 + 指定计数列。 */
    private long insertTagged(long authorId, String title, long tagId,
                              int likeCount, int collectCount, int viewCount) {
        long id = insertArticle(authorId, 1L, title, "正文内容", "正文内容", null,
                3, 1000, APPROVED, null, 0, viewCount, likeCount, collectCount, 0,
                "2026-10-01 09:00:00");
        associateTag(id, tagId);
        return id;
    }

    private long insertTaggedWithStatus(long authorId, String title, long tagId, int status, int deleted) {
        long id = insertArticle(authorId, 1L, title, "正文内容", "正文内容", null,
                3, 1000, status, null, deleted, 9999, 999, 999, 0, "2026-10-01 09:00:00");
        associateTag(id, tagId);
        return id;
    }

    private long insertUntagged(long authorId, String title, int likeCount, int collectCount, int viewCount) {
        return insertArticle(authorId, 1L, title, "正文内容", "正文内容", null,
                3, 1000, APPROVED, null, 0, viewCount, likeCount, collectCount, 0,
                "2026-10-01 09:00:00");
    }

    /** 兜底期望集合：STEP 1 = 热门标签 TOP3 下的可见热门卡片，空则 STEP 2 = 全站热门卡片。 */
    private List<Long> expectedHotTagFallback(long userId) {
        List<Long> hotTagIds = jdbc.queryForList(
                "SELECT atg.tag_id FROM article_tag atg"
                        + " INNER JOIN tag t ON t.id = atg.tag_id AND t.deleted = 0"
                        + " INNER JOIN article a ON a.id = atg.article_id AND a.status = 2 AND a.deleted = 0"
                        + " GROUP BY atg.tag_id"
                        + " ORDER BY COUNT(*) DESC, atg.tag_id ASC"
                        + " LIMIT 3",
                Long.class);
        if (!hotTagIds.isEmpty()) {
            List<Long> byTags = expectedVisibleTagCards(hotTagIds, userId);
            if (!byTags.isEmpty()) {
                return byTags;
            }
        }
        return expectedHotCards(userId);
    }

    /** 全站热门期望序列：可见 + 排除本人已互动 + 最热公式前 6。 */
    private List<Long> expectedHotCards(long userId) {
        return jdbc.queryForList(
                "SELECT a.id FROM article a"
                        + " WHERE a.status = 2 AND a.deleted = 0"
                        + " AND NOT EXISTS (SELECT 1 FROM like_record lr"
                        + "            WHERE lr.user_id = ? AND lr.article_id = a.id)"
                        + " AND NOT EXISTS (SELECT 1 FROM collect_record cr"
                        + "            WHERE cr.user_id = ? AND cr.article_id = a.id)"
                        + " ORDER BY (a.like_count + a.collect_count) DESC, a.view_count DESC, a.id DESC"
                        + " LIMIT 6",
                Long.class, userId, userId);
    }

    /** 期望集合：JDBC 直查库，与接口同口径（可见 + 标签 + 排除已互动 + 最热公式 + 6 条上限）。 */
    private List<Long> expectedVisibleTagCards(List<Long> tagIds, long userId) {
        String in = tagIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        return jdbc.queryForList(
                "SELECT a.id FROM article a"
                        + " WHERE a.status = 2 AND a.deleted = 0"
                        + " AND EXISTS (SELECT 1 FROM article_tag atg"
                        + "            WHERE atg.article_id = a.id AND atg.tag_id IN (" + in + "))"
                        + " AND NOT EXISTS (SELECT 1 FROM like_record lr"
                        + "            WHERE lr.user_id = ? AND lr.article_id = a.id)"
                        + " AND NOT EXISTS (SELECT 1 FROM collect_record cr"
                        + "            WHERE cr.user_id = ? AND cr.article_id = a.id)"
                        + " ORDER BY (a.like_count + a.collect_count) DESC, a.view_count DESC, a.id DESC"
                        + " LIMIT 6",
                Long.class, userId, userId);
    }

    /** 只读性快照：各表行数 + article 四个计数列之和。 */
    private String snapshot() {
        return jdbc.queryForObject(
                "SELECT CONCAT("
                        + " (SELECT COUNT(*) FROM article), '|',"
                        + " (SELECT COUNT(*) FROM article_tag), '|',"
                        + " (SELECT COUNT(*) FROM like_record), '|',"
                        + " (SELECT COUNT(*) FROM collect_record), '|',"
                        + " (SELECT COUNT(*) FROM comment), '|',"
                        + " (SELECT COALESCE(SUM(view_count), 0) FROM article), '|',"
                        + " (SELECT COALESCE(SUM(like_count), 0) FROM article), '|',"
                        + " (SELECT COALESCE(SUM(collect_count), 0) FROM article)"
                        + ")",
                String.class);
    }

    private List<Long> articleIds(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        array.forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }
}
