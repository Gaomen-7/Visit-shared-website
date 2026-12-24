package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 目的地聚合页与首页剩余三区块集成测试（FR-DST-01 / FR-HOME-01 / 方案 §8.4）。
 *
 * <p>覆盖：聚合页 404（不存在 / 已逻辑删）、仅返回该目的地通过态未删攻略、最新/最热排序与非法排序 400、
 * 首页热门/最新攻略条数上限 8 与可见性过滤、热门目的地按可见攻略数 DESC 并列 id ASC 聚合（排除非通过态、
 * 已删攻略与已删目的地，0 篇不排除，固定 6 个上限）、攻略卡片 VO 严格 11 件字段。
 */
class HomeAndDestinationReadApiTest extends ReadApiTestSupport {

    private static final Set<String> CARD_FIELDS = new HashSet<>(Arrays.asList(
            "id", "title", "coverImg", "authorNickname", "viewCount", "likeCount", "collectCount",
            "commentCount", "days", "cost", "createTime"));

    // ------------------------------------------------------------------
    // 1. 目的地聚合页（FR-DST-01）
    // ------------------------------------------------------------------

    @Test
    void destinationPageReturnsOnlyVisibleArticlesOfThatDestination() throws Exception {
        String token = registerAndLogin("dstauthor", "123456");
        long uid = userIdOf("dstauthor");
        long dst = insertDestination("三亚");
        long otherDst = insertDestination("青岛");
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 10, 12, 0, 0);

        long a1 = insertArticle(uid, dst, "三亚旧攻略", "<p>旧</p>", "旧", 3, 1000,
                100, 1, 1, 0, 2, 0, t0.minusDays(2));
        long a2 = insertArticle(uid, dst, "三亚新攻略", "<p>新</p>", "新", 3, 1000,
                1, 9, 0, 0, 2, 0, t0);
        // 同目的地的非通过态与已删通过态
        insertArticle(uid, dst, "草稿", "草稿", 0, 0);
        insertArticle(uid, dst, "待审", "待审", 1, 0);
        insertArticle(uid, dst, "驳回", "驳回", 3, 0);
        insertArticle(uid, dst, "下架", "下架", 4, 0);
        insertArticle(uid, dst, "通过但已删", "已删", 2, 1);
        // 其他目的地的通过态
        long other = insertArticle(uid, otherDst, "青岛攻略", "青岛", 2, 0);

        // 默认最新：create_time DESC，并列 id DESC
        ResponseEntity<String> latestResp = getWithToken("/api/destination/" + dst + "/article/page", token);
        assertThat(latestResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode latest = body(latestResp).path("data");
        assertThat(latest.path("total").asLong()).isEqualTo(2);
        assertThat(latest.path("pages").asLong()).isEqualTo(1);
        assertThat(idsOf(latest.path("records"))).containsExactly(a2, a1);
        assertThat(idsOf(latest.path("records"))).doesNotContain(other);
        // 聚合页返回卡片 VO：严格 11 件字段
        for (JsonNode card : latest.path("records")) {
            assertCardShape(card);
            assertThat(card.path("authorNickname").asText()).isEqualTo("dstauthor");
        }

        // sort=latest 与缺省一致；sort=hot 按最热公式（a2 热度 9 > a1 热度 2）
        JsonNode explicitLatest = body(getWithToken(
                "/api/destination/" + dst + "/article/page?sort=latest", null)).path("data");
        assertThat(idsOf(explicitLatest.path("records"))).containsExactly(a2, a1);
        JsonNode hot = body(getWithToken(
                "/api/destination/" + dst + "/article/page?sort=hot", token)).path("data");
        assertThat(idsOf(hot.path("records"))).containsExactly(a2, a1);

        // 分页
        JsonNode page2 = body(getWithToken(
                "/api/destination/" + dst + "/article/page?pageNum=2&pageSize=1", null)).path("data");
        assertThat(page2.path("records")).hasSize(1);
        assertThat(idsOf(page2.path("records"))).containsExactly(a1);

        // 非法排序 → 400
        assertErrorEnvelope(getWithToken("/api/destination/" + dst + "/article/page?sort=hotest", null), 400);

        // 存在但无可见攻略 → 200 + 空 records（非 404）
        long emptyDst = insertDestination("空目的地");
        ResponseEntity<String> emptyResp = getWithToken("/api/destination/" + emptyDst + "/article/page", null);
        assertThat(emptyResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode emptyData = body(emptyResp).path("data");
        assertThat(emptyData.path("records")).isEmpty();
        assertThat(emptyData.path("total").asLong()).isZero();
    }

    @Test
    void destinationPageReturns404ForMissingOrDeletedDestination() throws Exception {
        long deletedDst = insertDestination("已逻辑删目的地", 0, 1);
        assertErrorEnvelope(getWithToken("/api/destination/" + deletedDst + "/article/page", null), 404);
        assertErrorEnvelope(getWithToken("/api/destination/999999/article/page", null), 404);
        // 既有目的地简介接口保持原口径：已删 404
        assertErrorEnvelope(getWithToken("/api/destination/" + deletedDst, null), 404);
    }

    // ------------------------------------------------------------------
    // 2. 首页热门 / 最新攻略区块（FR-HOME-01）
    // ------------------------------------------------------------------

    @Test
    void homeArticleBlocksFilterVisibilityLimitEightAndSortCorrectly() throws Exception {
        String token = registerAndLogin("homeauthor", "123456");
        long uid = userIdOf("homeauthor");
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "旅行家", uid);
        long dst = insertDestination("首页目的地");
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

        // 12 篇通过态：create_time 递增（i 越大越新），热度递减（i 越小越热）
        long[] approved = new long[12];
        for (int i = 0; i < 12; i++) {
            approved[i] = insertArticle(uid, dst, "通过攻略" + i, "<p>正文" + i + "</p>", "正文" + i,
                    3, 1000, i, 11 - i, 0, 0, 2, 0, t0.plusMinutes(i));
        }
        // 非通过态 / 已删通过态即使热度极高也不得出现
        long draft = insertArticle(uid, dst, "高热度草稿", "<p>草稿</p>", "草稿", 1, 100,
                9999, 99, 99, 9, 0, 0, t0.plusHours(5));
        long pending = insertArticle(uid, dst, "高热度待审", "<p>待审</p>", "待审", 1, 100,
                9999, 99, 99, 9, 1, 0, t0.plusHours(5));
        long rejected = insertArticle(uid, dst, "高热度驳回", "<p>驳回</p>", "驳回", 1, 100,
                9999, 99, 99, 9, 3, 0, t0.plusHours(5));
        long offShelf = insertArticle(uid, dst, "高热度下架", "<p>下架</p>", "下架", 1, 100,
                9999, 99, 99, 9, 4, 0, t0.plusHours(5));
        long deleted = insertArticle(uid, dst, "高热度已删", "<p>已删</p>", "已删", 1, 100,
                9999, 99, 99, 9, 2, 1, t0.plusHours(5));

        ResponseEntity<String> latestResp = getWithToken("/api/home/article/latest", null);
        assertThat(latestResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode latest = body(latestResp).path("data");
        assertThat(latest.isArray()).isTrue();
        assertThat(latest).hasSize(8);
        // 最新：create_time DESC → 11..4
        List<Long> expectedLatest = new ArrayList<>();
        for (int i = 11; i >= 4; i--) {
            expectedLatest.add(approved[i]);
        }
        assertThat(idsOf(latest)).containsExactlyElementsOf(expectedLatest);

        ResponseEntity<String> hotResp = getWithToken("/api/home/article/hot", null);
        assertThat(hotResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode hot = body(hotResp).path("data");
        assertThat(hot).hasSize(8);
        // 最热：like_count + collect_count DESC → 11..4 对应 approved[0..7]
        List<Long> expectedHot = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            expectedHot.add(approved[i]);
        }
        assertThat(idsOf(hot)).containsExactlyElementsOf(expectedHot);

        // 两张卡片列表均为严格 11 件字段，作者昵称已 join 装配
        for (JsonNode card : latest) {
            assertCardShape(card);
            assertThat(card.path("authorNickname").asText()).isEqualTo("旅行家");
        }
        for (JsonNode card : hot) {
            assertCardShape(card);
        }

        // 非通过态与已删数据不出现在任何区块
        for (JsonNode card : hot) {
            assertThat(card.path("id").asLong())
                    .isNotIn(draft, pending, rejected, offShelf, deleted);
        }
        for (JsonNode card : latest) {
            assertThat(card.path("id").asLong())
                    .isNotIn(draft, pending, rejected, offShelf, deleted);
        }
        // 登录用户与游客看到同一公开口径
        assertThat(idsOf(body(getWithToken("/api/home/article/hot", token)).path("data")))
                .containsExactlyElementsOf(expectedHot);
    }

    @Test
    void homeBlocksReturnEmptyArraysWhenNoVisibleData() throws Exception {
        for (String path : Arrays.asList("/api/home/article/hot", "/api/home/article/latest",
                "/api/home/destination/hot")) {
            ResponseEntity<String> resp = getWithToken(path, null);
            assertThat(resp.getStatusCodeValue()).isEqualTo(200);
            JsonNode data = body(resp).path("data");
            assertThat(data.isArray()).isTrue();
            assertThat(data).isEmpty();
        }
    }

    // ------------------------------------------------------------------
    // 3. 首页热门目的地（FR-HOME-01）
    // ------------------------------------------------------------------

    @Test
    void homeHotDestinationsCountOnlyVisibleArticlesAndExcludeDeletedDestinations() throws Exception {
        String token = registerAndLogin("dsthot", "123456");
        long uid = userIdOf("dsthot");

        long dstA = insertDestination("甲目的地");
        long dstB = insertDestination("乙目的地");
        long dstC = insertDestination("丙目的地");
        long dstE = insertDestination("丁目的地");
        long dstDeleted = insertDestination("已删目的地", 0, 1);

        // 甲：2 篇通过 + 1 草稿 + 1 已删通过 → 计 2
        insertArticle(uid, dstA, "甲1", "正文", 2, 0);
        insertArticle(uid, dstA, "甲2", "正文", 2, 0);
        insertArticle(uid, dstA, "甲草稿", "正文", 0, 0);
        insertArticle(uid, dstA, "甲已删", "正文", 2, 1);
        // 乙：2 篇通过（与甲并列，id 更大排后） → 计 2
        insertArticle(uid, dstB, "乙1", "正文", 2, 0);
        insertArticle(uid, dstB, "乙2", "正文", 2, 0);
        // 丙：仅 1 篇草稿 → 计 0，但不排除、排尾部
        insertArticle(uid, dstC, "丙草稿", "正文", 0, 0);
        // 丁：1 篇通过 → 计 1
        insertArticle(uid, dstE, "丁1", "正文", 2, 0);
        // 已删目的地：即使挂通过态攻略也不得上榜
        insertArticle(uid, dstDeleted, "已删目的地1", "正文", 2, 0);
        insertArticle(uid, dstDeleted, "已删目的地2", "正文", 2, 0);
        insertArticle(uid, dstDeleted, "已删目的地3", "正文", 2, 0);

        ResponseEntity<String> resp = getWithToken("/api/home/destination/hot", token);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(resp).path("data");
        assertThat(data.isArray()).isTrue();
        // 不足 6 个返回实际条数；已删目的地被排除
        assertThat(data).hasSize(4);
        assertThat(idsOf(data)).containsExactly(dstA, dstB, dstE, dstC);
        assertThat(articleCounts(data)).containsExactly(2L, 2L, 1L, 0L);

        // 字段：id / name / coverImg / articleCount
        JsonNode first = data.get(0);
        assertThat(fieldNames(first)).containsExactlyInAnyOrder("id", "name", "coverImg", "articleCount");
        assertThat(first.path("name").asText()).isEqualTo("甲目的地");
        assertThat(first.path("coverImg").asText()).isEqualTo("/uploads/202612/dst.jpg");
    }

    @Test
    void homeHotDestinationsLimitedToSix() throws Exception {
        String token = registerAndLogin("dstlimit", "123456");
        long uid = userIdOf("dstlimit");

        long[] dsts = new long[7];
        for (int i = 0; i < 7; i++) {
            dsts[i] = insertDestination("目的地" + i);
            for (int j = 0; j < i; j++) {
                insertArticle(uid, dsts[i], "攻略" + i + "-" + j, "正文", 2, 0);
            }
        }

        JsonNode data = body(getWithToken("/api/home/destination/hot", token)).path("data");
        assertThat(data).hasSize(6);
        // 攻略数 6..1 降序；0 篇的 dsts[0] 被挤出前 6
        assertThat(idsOf(data)).containsExactly(dsts[6], dsts[5], dsts[4], dsts[3], dsts[2], dsts[1]);
        assertThat(articleCounts(data)).containsExactly(6L, 5L, 4L, 3L, 2L, 1L);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private List<Long> idsOf(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : array) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }

    private List<Long> articleCounts(JsonNode array) {
        List<Long> counts = new ArrayList<>();
        for (JsonNode n : array) {
            counts.add(n.path("articleCount").asLong());
        }
        return counts;
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private void assertCardShape(JsonNode card) {
        assertThat(fieldNames(card)).containsExactlyInAnyOrderElementsOf(CARD_FIELDS);
    }
}