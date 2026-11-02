package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 03：首页热门攻略缓存（FR-CACHE-01 缓存半边，键 home:hot，TTL 5 分钟）。
 *
 * <p>判据一律从 HTTP 响应观察：TTL 内数据不变、TTL 后更新、与直查一致、非可见攻略不外泄、
 * 只覆盖热门区块。Redis 键本身不作为判据（仅降级类用例直接依赖「连不上」这一外部事实）。
 */
class HomeHotCacheApiTest extends HomeCacheTestSupport {

    @Test
    void dataStaysUnchangedWithinTtlEvenAfterHotterArticleAppears() throws Exception {
        long author = registerUser("hot_cache_within");
        for (int i = 1; i <= 8; i++) {
            insertVisibleWithHeat(author, "缓存内-A-" + i, i, 0);
        }
        List<Long> first = hotIds();
        assertThat(first).hasSize(8);

        // 库里新增一条更热的可见攻略：TTL 内刷新仍返回第一次的缓存值。
        insertVisibleWithHeat(author, "缓存内-更热", 500, 500);
        List<Long> second = hotIds();

        assertThat(second).containsExactlyElementsOf(first);
        assertThat(second).doesNotContain(articleIdOfTitle("缓存内-更热"));
    }

    @Test
    void cacheMatchesDirectHotQueryExactly() throws Exception {
        long author = registerUser("hot_cache_direct");
        for (int i = 1; i <= 12; i++) {
            insertVisibleWithHeat(author, "直查对照-" + i, i, i % 3);
        }

        assertThat(hotIds()).containsExactlyElementsOf(directHotIdsFromDb());
    }

    @Test
    void cacheNeverExposesNonFrontVisibleArticles() throws Exception {
        long author = registerUser("hot_cache_leak");
        List<Long> visible = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            visible.add(insertVisibleWithHeat(author, "可见-" + i, i, 0));
        }

        // 五态 + 已逻辑删样本，各自给足热度：缓存回源也必须先过可见性。
        long draft = insertArticle(author, 1L, "泄漏-草稿", "正文", "正文", null,
                3, 1000, DRAFT, null, 0, 0, 900, 900, 0, "2026-10-01 09:00:00");
        long pending = insertArticle(author, 1L, "泄漏-待审", "正文", "正文", null,
                3, 1000, PENDING, null, 0, 0, 800, 800, 0, "2026-10-01 09:00:00");
        long rejected = insertArticle(author, 1L, "泄漏-驳回", "正文", "正文", null,
                3, 1000, REJECTED, "理由", 0, 0, 700, 700, 0, "2026-10-01 09:00:00");
        long off = insertArticle(author, 1L, "泄漏-下架", "正文", "正文", null,
                3, 1000, OFF, "原因", 0, 0, 600, 600, 0, "2026-10-01 09:00:00");
        long deleted = insertArticle(author, 1L, "泄漏-已删", "正文", "正文", null,
                3, 1000, APPROVED, null, 1, 0, 500, 500, 0, "2026-10-01 09:00:00");

        List<Long> ids = hotIds();
        assertThat(ids).hasSize(8);
        assertThat(ids).containsExactlyInAnyOrderElementsOf(visible);
        assertThat(ids).doesNotContain(draft, pending, rejected, off, deleted);
    }

    @Test
    void onlyHotBlockIsCachedOtherBlocksStayRealtime() throws Exception {
        long author = registerUser("hot_cache_scope");
        for (int i = 1; i <= 8; i++) {
            insertVisibleWithHeat(author, "区块范围-" + i, i, 0);
        }
        List<Long> hotBefore = hotIds();

        // 缓存已建立后，其余三个区块的数据变化必须立刻可见。
        insertCarousel("/uploads/scope.png", "ARTICLE", 1L, 0, 1);
        long newest = insertVisibleAt(author, 2L, "区块范围-最新", "2026-10-20 09:00:00");
        long destArticle = insertVisibleAt(author, 2L, "区块范围-目的地", "2026-10-01 09:00:00");

        JsonNode carousel = getHome("/api/home/carousel");
        assertThat(carousel.size()).isEqualTo(1);
        assertThat(carousel.get(0).path("imgUrl").asText()).isEqualTo("/uploads/scope.png");

        JsonNode latest = getHome("/api/home/article/latest");
        assertThat(ids(latest, "id").get(0)).isEqualTo(newest);

        JsonNode destinations = getHome("/api/home/destination/hot");
        assertThat(articleCountOfDestination(destinations, 2L)).isEqualTo(2);

        // 热门区块在此期间仍是第一次的缓存值（新攻略因不满 TTL 不进入）。
        List<Long> hotAfter = hotIds();
        assertThat(hotAfter).containsExactlyElementsOf(hotBefore);
        assertThat(hotAfter).doesNotContain(newest, destArticle);
    }

    // ------------------------------------------------------------------- 工具

    private long articleIdOfTitle(String title) {
        return jdbc.queryForObject("SELECT id FROM article WHERE title = ?", Long.class, title);
    }

    private long articleCountOfDestination(JsonNode array, long destinationId) {
        for (JsonNode node : array) {
            if (node.path("id").asLong() == destinationId) {
                return node.path("articleCount").asLong();
            }
        }
        throw new AssertionError("热门目的地中找不到 id=" + destinationId);
    }
}
