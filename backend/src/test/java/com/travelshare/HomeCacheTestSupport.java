package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 首页热门缓存用例的造数与观测助手：造数只走 JDBC，判据只从 HTTP 响应观察。
 */
abstract class HomeCacheTestSupport extends ArticleTestSupport {

    /** 前台可见、指定热度分的攻略夹具（目的地 1，便于稳定参与最热排序）。 */
    protected long insertVisibleWithHeat(long author, String title, int likeCount, int collectCount) {
        return insertArticle(author, 1L, title, "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, likeCount, collectCount, 0, "2026-10-01 09:00:00");
    }

    protected long insertVisibleAt(long author, long destinationId, String title, String createTime) {
        return insertArticle(author, destinationId, title, "正文", "正文", null,
                3, 1000, APPROVED, null, 0, 0, 0, 0, 0, createTime);
    }

    protected List<Long> hotIds() throws Exception {
        return ids(getHome("/api/home/article/hot"), "id");
    }

    /**
     * 最热公式的直接查库对照（独立事实源）：避免用同一条 HTTP 读路径自证。
     * 条件与公式按 GDD 口径写死：前台可见（status=2 且 deleted=0）+ 最热公式。
     */
    protected List<Long> directHotIdsFromDb() {
        return jdbc.queryForList(
                "SELECT id FROM article WHERE status = 2 AND deleted = 0"
                        + " ORDER BY (like_count + collect_count) DESC, view_count DESC, id DESC LIMIT 8",
                Long.class);
    }

    protected JsonNode getHome(String path) throws Exception {
        ResponseEntity<String> response = rest.exchange(path, HttpMethod.GET,
                new HttpEntity<>(new HttpHeaders()), String.class);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    protected void insertCarousel(String imgUrl, String targetType, long targetId, int sort, int status) {
        jdbc.update("INSERT INTO carousel (img_url, target_type, target_id, sort, status, deleted)"
                        + " VALUES (?, ?, ?, ?, ?, 0)",
                imgUrl, targetType, targetId, sort, status);
    }

    protected List<Long> ids(JsonNode array, String field) {
        List<Long> result = new ArrayList<>();
        array.forEach(node -> result.add(node.path(field).asLong()));
        return result;
    }
}
