package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 08：首页四区块取数（H2，公开档 /api/home）。
 *
 * <p>判据只从 HTTP 响应观察：各区块条数上限、排序口径、仅前台可见、轮播仅启用未删按 sort 升序；
 * JDBC 只做造数与终态核对。四条接口均为游客可读（本类所有请求都不带 Token）。
 */
class HomeApiTest extends ArticleTestSupport {

    /** 「不足 6 个返回实际条数」用例会临时逻辑删种子目的地，用例后恢复基线。 */
    @AfterEach
    void restoreSeedDestinations() {
        jdbc.update("UPDATE destination SET deleted = 0 WHERE id BETWEEN 1 AND 7");
    }

    // ---------------------------------------------------------------- 轮播

    /** 只返回启用未删项、按 sort ASC 升序、不设条数上限、不按目标可见性过滤。 */
    @Test
    void homeCarouselsOnlyEnabledUndeletedInSortOrderWithoutLimit() throws Exception {
        // 9 条启用项：sort 1–9，第一张有图、其余留空走占位图；指向不存在的目标也照常返回。
        for (int i = 1; i <= 9; i++) {
            insertCarousel(i == 1 ? "/uploads/home-carousel.png" : null, "ARTICLE", (long) i, i, 1, 0);
        }
        // 指向不存在目标的启用项：证明不按目标可见性过滤（点击后由落点页统一 404 兜底）。
        insertCarousel(null, "DESTINATION", 999999L, 3, 1, 0);
        // 停用与已逻辑删：必须被过滤掉（二者 sort 均为 0，若泄漏会排在最前）。
        insertCarousel(null, "ARTICLE", 1L, 0, 0, 0);
        insertCarousel(null, "ARTICLE", 1L, 0, 1, 1);

        JsonNode data = getData("/api/home/carousel");

        assertThat(data.size()).isEqualTo(10);
        assertThat(targetIds(data)).containsExactly(
                1L, 2L, 3L, 999999L, 4L, 5L, 6L, 7L, 8L, 9L);
        assertThat(data.get(0).path("imgUrl").asText()).isEqualTo("/uploads/home-carousel.png");
        assertThat(data.get(1).path("imgUrl").isNull()).isTrue();
        assertThat(data.get(0).path("targetType").asText()).isEqualTo("ARTICLE");
        assertThat(findTarget(data, 999999L).path("targetType").asText()).isEqualTo("DESTINATION");
    }

    // ------------------------------------------------------- 热门攻略 / 最新发布

    /** 最热公式前 8 条且仅前台可见：高分草稿 / 已删通过攻略不得挤进榜单。 */
    @Test
    void hotArticlesAreTopEightOfHotFormulaVisibleOnly() throws Exception {
        long author = registerUser("home_hot_author");
        List<Long> visible = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            visible.add(insertArticle(author, null, "首页-最热-" + i, "正文", "正文", null,
                    null, null, APPROVED, null, 0, 0, i, 0, 0, "2026-10-01 09:00:00"));
        }
        // 非前台可见样本：各自带更高热度分，验证可见性先于排序生效。
        insertArticle(author, null, "首页-最热-草稿", "正文", "正文", null,
                null, null, DRAFT, null, 0, 0, 50, 50, 0, "2026-10-01 09:00:00");
        insertArticle(author, null, "首页-最热-待审", "正文", "正文", null,
                null, null, PENDING, null, 0, 0, 40, 40, 0, "2026-10-01 09:00:00");
        insertArticle(author, null, "首页-最热-已删通过", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 30, 30, 0, "2026-10-01 09:00:00");

        JsonNode data = getData("/api/home/article/hot");

        assertThat(data.size()).isEqualTo(8);
        assertThat(articleIds(data)).containsExactly(
                visible.get(8), visible.get(7), visible.get(6), visible.get(5),
                visible.get(4), visible.get(3), visible.get(2), visible.get(1));
        assertThat(articleIds(data)).doesNotContain(visible.get(0));
    }

    /** 最新发布前 8 条：create_time DESC、并列 id DESC 破缺，仅前台可见。 */
    @Test
    void latestArticlesAreNewestEightWithIdDescTieBreakVisibleOnly() throws Exception {
        long author = registerUser("home_latest_author");
        List<Long> asc = new ArrayList<>();
        for (int day = 1; day <= 8; day++) {
            asc.add(insertApproved(author, "首页-最新-" + day,
                    String.format("2026-10-0%d 09:00:00", day)));
        }
        // 并列样本：同一 create_time，id DESC 破缺（后插入者排前）。
        long tieFirst = insertApproved(author, "首页-最新-并列-A", "2026-10-10 09:00:00");
        long tieSecond = insertApproved(author, "首页-最新-并列-B", "2026-10-10 09:00:00");
        // 非前台可见样本：发布时间更新也不得出现。
        insertArticle(author, null, "首页-最新-草稿", "正文", "正文", null,
                null, null, DRAFT, null, 0, 0, 0, 0, 0, "2026-10-11 09:00:00");
        insertArticle(author, null, "首页-最新-已删通过", "正文", "正文", null,
                null, null, APPROVED, null, 1, 0, 0, 0, 0, "2026-10-11 09:00:00");

        JsonNode data = getData("/api/home/article/latest");

        assertThat(data.size()).isEqualTo(8);
        assertThat(articleIds(data)).containsExactly(
                tieSecond, tieFirst,
                asc.get(7), asc.get(6), asc.get(5), asc.get(4), asc.get(3), asc.get(2));
    }

    // ------------------------------------------------------------ 热门目的地

    /** 按前台可见攻略数 DESC、并列 id ASC 取前 6；0 篇目的地不排除、排尾部；已删目的地不出现。 */
    @Test
    void hotDestinationsRankByVisibleArticleCountAndTakeSix() throws Exception {
        long author = registerUser("home_dst_author");
        repeatApprovedAt(author, 1L, 3);
        repeatApprovedAt(author, 2L, 2);
        repeatApprovedAt(author, 3L, 1);
        // 目的地 4 只有非前台可见攻略：计数为 0，但仍作为入口留在尾部。
        insertArticle(author, 4L, "首页-目的地-4-草稿", "正文", "正文", null,
                null, null, DRAFT, null, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
        // 已逻辑删的目的地带 2 篇可见攻略：不得进榜。
        long deletedDestination = insertDestination("首页-已删目的地", 1);
        repeatApprovedAt(author, deletedDestination, 2);

        JsonNode data = getData("/api/home/destination/hot");

        // 种子目的地 1–7 全部在候选内；前 6 = 1(3) / 2(2) / 3(1) / 4,5,6(0，id ASC)，7 被截断。
        assertThat(data.size()).isEqualTo(6);
        assertThat(destinationIds(data)).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
        assertThat(articleCounts(data)).containsExactly(3L, 2L, 1L, 0L, 0L, 0L);
        assertThat(destinationIds(data)).doesNotContain(deletedDestination);
        assertThat(data.get(0).path("name").asText()).isNotBlank();
    }

    /** 不足 6 个未删目的地时返回实际条数。 */
    @Test
    void hotDestinationsReturnActualCountWhenFewerThanSix() throws Exception {
        jdbc.update("UPDATE destination SET deleted = 1 WHERE id BETWEEN 1 AND 7");
        long first = insertDestination("首页-不足六-1", 0);
        long second = insertDestination("首页-不足六-2", 0);
        long third = insertDestination("首页-不足六-3", 0);

        JsonNode data = getData("/api/home/destination/hot");

        assertThat(data.size()).isEqualTo(3);
        // 全部 0 篇：按 id ASC 排列。
        assertThat(destinationIds(data)).containsExactly(first, second, third);
    }

    // ---------------------------------------------------------------- 工具

    private JsonNode getData(String path) throws Exception {
        ResponseEntity<String> response = rest.exchange(path, HttpMethod.GET,
                new HttpEntity<>(new HttpHeaders()), String.class);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private void insertCarousel(String imgUrl, String targetType, long targetId,
                                int sort, int status, int deleted) {
        jdbc.update("INSERT INTO carousel (img_url, target_type, target_id, sort, status, deleted)"
                        + " VALUES (?, ?, ?, ?, ?, ?)",
                imgUrl, targetType, targetId, sort, status, deleted);
    }

    private long insertDestination(String name, int deleted) {
        jdbc.update("INSERT INTO destination (name, sort, deleted) VALUES (?, ?, ?)", name, 900, deleted);
        return jdbc.queryForObject("SELECT id FROM destination WHERE name = ?", Long.class, name);
    }

    private void repeatApprovedAt(long author, long destinationId, int count) {
        for (int i = 1; i <= count; i++) {
            insertApprovedAt(author, destinationId, "首页-目的地-" + destinationId + "-" + i);
        }
    }

    private List<Long> articleIds(JsonNode array) {
        return ids(array, "id");
    }

    private List<Long> destinationIds(JsonNode array) {
        return ids(array, "id");
    }

    private List<Long> targetIds(JsonNode array) {
        return ids(array, "targetId");
    }

    private List<Long> ids(JsonNode array, String field) {
        List<Long> result = new ArrayList<>();
        array.forEach(node -> result.add(node.path(field).asLong()));
        return result;
    }

    private List<Long> articleCounts(JsonNode array) {
        List<Long> result = new ArrayList<>();
        array.forEach(node -> result.add(node.path("articleCount").asLong()));
        return result;
    }

    private JsonNode findTarget(JsonNode array, long targetId) {
        for (JsonNode node : array) {
            if (node.path("targetId").asLong() == targetId) {
                return node;
            }
        }
        throw new AssertionError("列表中找不到目标 " + targetId);
    }
}
