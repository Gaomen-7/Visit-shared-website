package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 后台攻略审核与治理集成测试（FR-AUDIT-01 / SRS §1.3 边 ②③⑥⑦ / GDD §0.1）。
 *
 * <p>覆盖：ADMIN 权限边界（401 / 403）、五态八条边全链路（T2/T3/T5 联动）、理由校验与留痕生命周期、
 * 乐观锁冲突 400、四计数解耦、后台列表筛选 / 批量装配与任意状态详情不累加浏览量、已删 / 不存在 404。
 */
class AdminAuditApiTest extends ReadApiTestSupport {

    private static final String CONFLICT_MESSAGE = "内容状态已变更，请刷新后重试";
    private static final Set<String> ADMIN_ARTICLE_FIELDS = new HashSet<>(Arrays.asList(
            "id", "title", "coverImg", "authorId", "authorNickname", "destinationId", "destinationName",
            "tags", "status", "rejectReason", "viewCount", "likeCount", "collectCount", "commentCount",
            "createTime", "updateTime"));

    // ------------------------------------------------------------------
    // 1. 统一权限边界：游客 401、普通用户 403
    // ------------------------------------------------------------------

    @Test
    void adminEndpointsRejectGuestAndNormalUser() throws Exception {
        String userToken = registerAndLogin("plainuser", "123456");
        Map<String, Object> auditBody = new LinkedHashMap<>();
        auditBody.put("articleId", 1);
        auditBody.put("action", "APPROVE");
        Map<String, Object> reasonBody = new LinkedHashMap<>();
        reasonBody.put("rejectReason", "违规");
        String auditJson = objectMapper.writeValueAsString(auditBody);
        String reasonJson = objectMapper.writeValueAsString(reasonBody);

        List<String[]> gets = Arrays.asList(
                new String[] {"/api/admin/article/page"},
                new String[] {"/api/admin/article/1"});
        for (String[] g : gets) {
            assertErrorEnvelope(getWithToken(g[0], null), 401);
            assertErrorEnvelope(getWithToken(g[0], userToken), 403);
        }
        assertErrorEnvelope(putJson("/api/admin/article/audit", auditJson, null), 401);
        assertErrorEnvelope(putJson("/api/admin/article/audit", auditJson, userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/article/1/off-shelf", reasonJson, null), 401);
        assertErrorEnvelope(putJson("/api/admin/article/1/off-shelf", reasonJson, userToken), 403);
        assertErrorEnvelope(putJson("/api/admin/article/1/restore", "{}", null), 401);
        assertErrorEnvelope(putJson("/api/admin/article/1/restore", "{}", userToken), 403);
    }

    // ------------------------------------------------------------------
    // 2. 五态八条边全链路闭环（核心验收用例）
    // ------------------------------------------------------------------

    @Test
    void fullFiveStateLifecycleAcrossAuthorAndAdminEdges() throws Exception {
        String author = registerAndLogin("lifeauthor", "123456");
        String admin = adminToken();
        long dst = createDestination(admin, "生命周期目的地");
        long tag = createTag(admin, "生命周期标签");

        // 草稿(0) → 提交(1)：T2 组合提交
        Map<String, Object> payload = submitPayload("生命周期攻略", dst, tag);
        payload.put("action", "SUBMIT");
        ResponseEntity<String> created = postJson("/api/article", objectMapper.writeValueAsString(payload), author);
        assertThat(created.getStatusCodeValue()).isEqualTo(200);
        long id = body(created).path("data").path("id").asLong();
        assertThat(articleStatus(id)).isEqualTo(1);
        // 待审：前台不可见（T3 公开读路径）
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);

        // 边 ③ 驳回：理由为空 / 纯空白 / 超长 → 400，状态不变
        assertErrorEnvelope(adminAudit(admin, id, "REJECT", null), 400);
        assertErrorEnvelope(adminAudit(admin, id, "REJECT", "   "), 400);
        assertErrorEnvelope(adminAudit(admin, id, "REJECT", "字".repeat(501)), 400);
        assertThat(articleStatus(id)).isEqualTo(1);

        // 边 ③ 驳回成功：写 reject_reason，作者预览可见理由，游客不可见
        assertThat(adminAudit(admin, id, "REJECT", "  内容不完整，请补充行程  ").getStatusCodeValue()).isEqualTo(200);
        assertThat(articleStatus(id)).isEqualTo(3);
        assertThat(rejectReason(id)).isEqualTo("内容不完整，请补充行程");
        ResponseEntity<String> preview = getWithToken("/api/article/" + id, author);
        assertThat(preview.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(preview).path("data").path("status").asInt()).isEqualTo(3);
        assertThat(body(preview).path("data").path("rejectReason").asText()).isEqualTo("内容不完整，请补充行程");
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);

        // 边 ④ 作者编辑存草稿：status=3→0，理由留痕仍在（GDD §0.1）
        Map<String, Object> editDraft = submitPayload("生命周期攻略·修订", dst, tag);
        editDraft.put("action", "DRAFT");
        ResponseEntity<String> drafted = putJson("/api/article/" + id,
                objectMapper.writeValueAsString(editDraft), author);
        assertThat(drafted.getStatusCodeValue()).isEqualTo(200);
        assertThat(articleStatus(id)).isZero();
        assertThat(rejectReason(id)).isEqualTo("内容不完整，请补充行程");
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);

        // 边 ① 作者重投：status=0→1，理由置空
        ResponseEntity<String> resubmitted = putJson("/api/article/" + id,
                objectMapper.writeValueAsString(submitPayload("生命周期攻略·修订", dst, tag)), author);
        assertThat(resubmitted.getStatusCodeValue()).isEqualTo(200);
        assertThat(articleStatus(id)).isEqualTo(1);
        assertThat(rejectReason(id)).isNull();

        // 预置四计数，验证四条管理端边全程不触碰计数（计数解耦）
        jdbc.update("UPDATE article SET view_count = 11, like_count = 4, collect_count = 3, comment_count = 2 "
                + "WHERE id = ?", id);

        // 边 ② 审核通过：status=1→2；前台列表 / 详情立即可见
        assertThat(adminAudit(admin, id, "APPROVE", null).getStatusCodeValue()).isEqualTo(200);
        assertThat(articleStatus(id)).isEqualTo(2);
        assertThat(rejectReason(id)).isNull();
        assertCounters(id, 11, 4, 3, 2);

        JsonNode frontList = body(getWithToken("/api/article/page?keyword=" + encode("生命周期攻略·修订"), null))
                .path("data");
        assertThat(frontList.path("total").asLong()).isEqualTo(1);
        assertThat(frontList.path("records").get(0).path("id").asLong()).isEqualTo(id);

        ResponseEntity<String> visible = getWithToken("/api/article/" + id, null);
        assertThat(visible.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(visible).path("data").path("viewCount").asInt()).isEqualTo(12);
        assertCounters(id, 12, 4, 3, 2);

        // 边 ⑥ 违规下架：原因必填；status=2→4；前台立即不可见；计数保持原值
        assertErrorEnvelope(adminOffShelf(admin, id, null), 400);
        assertErrorEnvelope(adminOffShelf(admin, id, "  "), 400);
        assertErrorEnvelope(adminOffShelf(admin, id, "字".repeat(501)), 400);
        assertThat(articleStatus(id)).isEqualTo(2);

        assertThat(adminOffShelf(admin, id, "含违规广告内容").getStatusCodeValue()).isEqualTo(200);
        assertThat(articleStatus(id)).isEqualTo(4);
        assertThat(rejectReason(id)).isEqualTo("含违规广告内容");
        assertCounters(id, 12, 4, 3, 2);
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);
        assertThat(body(getWithToken("/api/article/page?keyword=" + encode("生命周期攻略·修订"), null))
                .path("data").path("total").asLong()).isZero();

        // 边 ⑦ 恢复上架：status=4→2；前台立即可见；计数保持原值；下架理由留痕不改写
        assertThat(adminRestore(admin, id).getStatusCodeValue()).isEqualTo(200);
        assertThat(articleStatus(id)).isEqualTo(2);
        assertThat(rejectReason(id)).isEqualTo("含违规广告内容");
        assertCounters(id, 12, 4, 3, 2);

        ResponseEntity<String> restored = getWithToken("/api/article/" + id, null);
        assertThat(restored.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(getWithToken("/api/article/page?keyword=" + encode("生命周期攻略·修订"), null))
                .path("data").path("total").asLong()).isEqualTo(1);
    }

    // ------------------------------------------------------------------
    // 3. 后台列表与详情（筛选、批量装配、任意状态详情不计浏览量）
    // ------------------------------------------------------------------

    @Test
    void adminListFiltersAssemblyAndDetailWithoutViewIncrement() throws Exception {
        String admin = adminToken();
        long uidA = userIdOf("admin");
        String authorToken = registerAndLogin("listwriter", "123456");
        long authorId = userIdOf("listwriter");
        jdbc.update("UPDATE user SET nickname = ? WHERE id = ?", "攻略作者", authorId);
        long dstA = insertDestination("列表目的地A", 0, 0);
        long dstB = insertDestination("列表目的地B", 0, 0);
        long tagA = insertTag("列表标签A");
        long tagB = insertTag("列表标签B");

        LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0, 0);
        long draft = insertArticle(authorId, dstA, "状态草稿标题", "<p>草稿正文</p>", "草稿正文", 3, 1000,
                5, 0, 0, 0, 0, 0, base);
        long pending = insertArticle(authorId, dstA, "状态待审标题", "<p>待审正文</p>", "待审正文", 3, 1000,
                5, 0, 0, 0, 1, 0, base.plusMinutes(1));
        long approved = insertArticle(authorId, dstB, "状态通过标题", "<p><span>通过正文</span></p>", "通过正文",
                3, 1000, 7, 0, 0, 0, 2, 0, base.plusMinutes(2));
        long rejected = insertArticle(authorId, dstB, "状态驳回标题", "<p>驳回正文</p>", "驳回正文", 3, 1000,
                5, 0, 0, 0, 3, 0, base.plusMinutes(3));
        long offShelf = insertArticle(authorId, dstA, "状态下架标题", "<p>下架正文</p>", "下架正文", 3, 1000,
                5, 0, 0, 0, 4, 0, base.plusMinutes(4));
        long deleted = insertArticle(authorId, dstA, "已删标题", "<p>已删正文</p>", "已删正文", 3, 1000,
                5, 0, 0, 0, 2, 1, base.plusMinutes(5));
        linkTag(approved, tagA);
        linkTag(approved, tagB);
        linkTag(draft, tagA);
        jdbc.update("UPDATE article SET reject_reason = ? WHERE id = ?", "驳回留痕", rejected);
        jdbc.update("UPDATE article SET reject_reason = ? WHERE id = ?", "下架留痕", offShelf);
        assertThat(uidA).isPositive();
        assertThat(authorToken).isNotBlank();

        // 默认分页：五态全量未删 5 条（排除已删），按 update_time DESC, id DESC
        ResponseEntity<String> pageResp = getWithToken("/api/admin/article/page", admin);
        assertThat(pageResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode pageData = body(pageResp).path("data");
        assertThat(pageData.path("total").asLong()).isEqualTo(5);
        List<Long> ids = idsOf(pageData.path("records"));
        assertThat(ids).containsExactly(offShelf, rejected, approved, pending, draft);
        assertThat(ids).doesNotContain(deleted);

        // 字段白名单 + 作者昵称 / 目的地 / 标签批量装配
        JsonNode first = pageData.path("records").get(0);
        assertThat(fieldNames(first)).containsExactlyInAnyOrderElementsOf(ADMIN_ARTICLE_FIELDS);
        assertThat(first.path("authorId").asLong()).isEqualTo(authorId);
        assertThat(first.path("authorNickname").asText()).isEqualTo("攻略作者");
        assertThat(first.path("destinationName").asText()).isEqualTo("列表目的地A");
        assertThat(first.path("rejectReason").asText()).isEqualTo("下架留痕");
        JsonNode approvedRow = null;
        for (JsonNode row : pageData.path("records")) {
            if (row.path("id").asLong() == approved) {
                approvedRow = row;
            }
        }
        assertThat(approvedRow).isNotNull();
        List<String> tagNames = new ArrayList<>();
        for (JsonNode t : approvedRow.path("tags")) {
            tagNames.add(t.path("name").asText());
        }
        assertThat(tagNames).containsExactly("列表标签A", "列表标签B");

        // 状态筛选
        JsonNode onlyRejected = body(getWithToken("/api/admin/article/page?status=3", admin)).path("data");
        assertThat(onlyRejected.path("total").asLong()).isEqualTo(1);
        assertThat(onlyRejected.path("records").get(0).path("id").asLong()).isEqualTo(rejected);

        // 非法状态 → 400
        assertErrorEnvelope(getWithToken("/api/admin/article/page?status=5", admin), 400);
        assertErrorEnvelope(getWithToken("/api/admin/article/page?status=-1", admin), 400);

        // 关键词只匹配 title + content_text，不匹配富文本标记 span
        JsonNode kw = body(getWithToken("/api/admin/article/page?keyword=" + encode("通过正文"), admin)).path("data");
        assertThat(kw.path("total").asLong()).isEqualTo(1);
        assertThat(kw.path("records").get(0).path("id").asLong()).isEqualTo(approved);
        assertThat(body(getWithToken("/api/admin/article/page?keyword=span", admin))
                .path("data").path("total").asLong()).isZero();

        // 目的地筛选 + 分页上限
        JsonNode dstPage = body(getWithToken("/api/admin/article/page?destinationId=" + dstA + "&pageSize=2&pageNum=1",
                admin)).path("data");
        assertThat(dstPage.path("total").asLong()).isEqualTo(3);
        assertThat(dstPage.path("records")).hasSize(2);
        assertThat(dstPage.path("pages").asLong()).isEqualTo(2);

        // 后台详情：任意未删状态可见，内容 / 标签 / 理由齐全，且不累加 view_count
        for (long id : new long[] {draft, pending, rejected, offShelf}) {
            ResponseEntity<String> detailResp = getWithToken("/api/admin/article/" + id, admin);
            assertThat(detailResp.getStatusCodeValue()).isEqualTo(200);
            assertThat(body(detailResp).path("data").path("id").asLong()).isEqualTo(id);
        }
        JsonNode approvedDetail = body(getWithToken("/api/admin/article/" + approved, admin)).path("data");
        assertThat(approvedDetail.path("content").asText()).contains("通过正文");
        assertThat(approvedDetail.path("tags")).hasSize(2);
        assertThat(approvedDetail.path("viewCount").asInt()).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, approved))
                .isEqualTo(7);
        JsonNode rejectedDetail = body(getWithToken("/api/admin/article/" + rejected, admin)).path("data");
        assertThat(rejectedDetail.path("rejectReason").asText()).isEqualTo("驳回留痕");

        // 已删 / 不存在 → 404
        assertErrorEnvelope(getWithToken("/api/admin/article/" + deleted, admin), 404);
        assertErrorEnvelope(getWithToken("/api/admin/article/999999", admin), 404);
    }

    // ------------------------------------------------------------------
    // 4. 状态机非法迁移、404 与乐观锁冲突
    // ------------------------------------------------------------------

    @Test
    void illegalTransitionsMissingReasonsAndOptimisticLockConflict() throws Exception {
        String admin = adminToken();
        String authorToken = registerAndLogin("bounduser", "123456");
        long authorId = userIdOf("bounduser");
        long dst = insertDestination("边界目的地");
        LocalDateTime t = LocalDateTime.of(2026, 12, 1, 12, 0, 0);
        long draft = insertArticle(authorId, dst, "草稿", "正文", 0, 0);
        long pending = insertArticle(authorId, dst, "待审", "正文", 1, 0);
        long approved = insertArticle(authorId, dst, "通过", "正文", 2, 0);
        long rejected = insertArticle(authorId, dst, "驳回", "正文", 3, 0);
        long offShelf = insertArticle(authorId, dst, "下架", "正文", 4, 0);
        long deletedPending = insertArticle(authorId, dst, "已删待审", "正文", 1, 1);
        long rejectedByInsert = insertKey("INSERT INTO article (user_id, destination_id, title, content, "
                + "content_text, cover_img, status, deleted, create_time, update_time) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", authorId, dst, "预置通过", "<p>正文</p>", "正文",
                DEFAULT_COVER, 2, 0, java.sql.Timestamp.valueOf(t), java.sql.Timestamp.valueOf(t));
        assertThat(rejectedByInsert).isPositive();
        assertThat(authorToken).isNotBlank();

        // 非法 / 缺失审核动作、缺失 articleId → 400
        assertErrorEnvelope(putJson("/api/admin/article/audit", "{\"articleId\":" + pending + "}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/article/audit",
                "{\"articleId\":" + pending + ",\"action\":\"PUBLISH\"}", admin), 400);
        assertErrorEnvelope(putJson("/api/admin/article/audit", "{\"action\":\"APPROVE\"}", admin), 400);
        assertThat(articleStatus(pending)).isEqualTo(1);

        // 对草稿 / 驳回 / 已通过执行通过与驳回：期望状态不符 → 400 冲突提示，库内不变
        for (long id : new long[] {draft, rejected, approved}) {
            ResponseEntity<String> approveResp = adminAudit(admin, id, "APPROVE", null);
            assertErrorEnvelope(approveResp, 400);
            assertThat(body(approveResp).path("message").asText()).isEqualTo(CONFLICT_MESSAGE);

            ResponseEntity<String> rejectResp = adminAudit(admin, id, "REJECT", "理由");
            assertErrorEnvelope(rejectResp, 400);
            assertThat(body(rejectResp).path("message").asText()).isEqualTo(CONFLICT_MESSAGE);
        }
        assertThat(articleStatus(draft)).isZero();
        assertThat(articleStatus(rejected)).isEqualTo(3);
        assertThat(articleStatus(approved)).isEqualTo(2);
        assertThat(rejectReason(approved)).isNull();

        // 下架只允许 approved；其他状态一律 400 冲突
        for (long id : new long[] {draft, pending, rejected, offShelf}) {
            ResponseEntity<String> resp = adminOffShelf(admin, id, "违规原因");
            assertErrorEnvelope(resp, 400);
            assertThat(body(resp).path("message").asText()).isEqualTo(CONFLICT_MESSAGE);
        }
        // 恢复上架只允许下架态
        for (long id : new long[] {draft, pending, approved, rejected}) {
            ResponseEntity<String> resp = adminRestore(admin, id);
            assertErrorEnvelope(resp, 400);
            assertThat(body(resp).path("message").asText()).isEqualTo(CONFLICT_MESSAGE);
        }

        // 乐观锁过时状态：同一待审攻略被两次审核，后到者 affected == 0 → 400 冲突
        assertThat(adminAudit(admin, pending, "APPROVE", null).getStatusCodeValue()).isEqualTo(200);
        ResponseEntity<String> stale = adminAudit(admin, pending, "REJECT", "过时驳回");
        assertErrorEnvelope(stale, 400);
        assertThat(body(stale).path("message").asText()).isEqualTo(CONFLICT_MESSAGE);
        assertThat(articleStatus(pending)).isEqualTo(2);
        assertThat(rejectReason(pending)).isNull();

        // 下架后重复下架 / 再次恢复后恢复：冲突 400
        assertThat(adminOffShelf(admin, approved, "违规下架").getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(adminOffShelf(admin, approved, "重复下架"), 400);
        assertThat(adminRestore(admin, approved).getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(adminRestore(admin, approved), 400);
        assertThat(articleStatus(approved)).isEqualTo(2);

        // 已删攻略（含已删待审）所有管理端迁移一律 404；不存在同样 404
        for (long id : new long[] {deletedPending, 999999L}) {
            assertErrorEnvelope(adminAudit(admin, id, "APPROVE", null), 404);
            assertErrorEnvelope(adminAudit(admin, id, "REJECT", "理由"), 404);
            assertErrorEnvelope(adminOffShelf(admin, id, "理由"), 404);
            assertErrorEnvelope(adminRestore(admin, id), 404);
        }
        assertThat(articleStatus(deletedPending)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT deleted FROM article WHERE id = ?", Integer.class,
                deletedPending)).isEqualTo(1);

        // 理由覆盖：待审（正常路径理由为空）通过后仍为空；下架写入 → 恢复保留 → 二次下架覆盖为新原因
        long over = insertArticle(authorId, dst, "覆盖理由", "正文", 1, 0);
        assertThat(adminAudit(admin, over, "APPROVE", null).getStatusCodeValue()).isEqualTo(200);
        assertThat(rejectReason(over)).isNull();
        assertThat(adminOffShelf(admin, over, "首次下架").getStatusCodeValue()).isEqualTo(200);
        assertThat(rejectReason(over)).isEqualTo("首次下架");
        assertThat(adminRestore(admin, over).getStatusCodeValue()).isEqualTo(200);
        assertThat(rejectReason(over)).isEqualTo("首次下架");
        assertThat(adminOffShelf(admin, over, "二次下架").getStatusCodeValue()).isEqualTo(200);
        assertThat(rejectReason(over)).isEqualTo("二次下架");
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private long createDestination(String admin, String name) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/destination", "{\"name\":\"" + name + "\"}", admin);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private long createTag(String admin, String name) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/tag", "{\"name\":\"" + name + "\"}", admin);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private Map<String, Object> submitPayload(String title, long destinationId, Long... tagIds) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("action", "SUBMIT");
        map.put("title", title);
        map.put("destinationId", destinationId);
        map.put("tagIds", Arrays.asList(tagIds));
        map.put("coverImg", "/uploads/202612/cover.jpg");
        map.put("content", "<p>这是一篇旅游攻略正文</p>");
        map.put("days", 3);
        map.put("cost", 1500);
        return map;
    }

    private ResponseEntity<String> adminAudit(String admin, Long articleId, String action, String reason)
            throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("articleId", articleId);
        map.put("action", action);
        if (reason != null) {
            map.put("rejectReason", reason);
        }
        return putJson("/api/admin/article/audit", objectMapper.writeValueAsString(map), admin);
    }

    private ResponseEntity<String> adminOffShelf(String admin, Long articleId, String reason) throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("rejectReason", reason);
        return putJson("/api/admin/article/" + articleId + "/off-shelf",
                objectMapper.writeValueAsString(map), admin);
    }

    private ResponseEntity<String> adminRestore(String admin, Long articleId) {
        HttpHeaders headers = bearerHeaders(admin);
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        return rest.exchange("/api/admin/article/" + articleId + "/restore", HttpMethod.PUT,
                new HttpEntity<>("{}", headers), String.class);
    }

    private int articleStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, id);
    }

    private String rejectReason(long id) {
        return jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, id);
    }

    private void assertCounters(long id, int view, int like, int collect, int comment) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT view_count, like_count, collect_count, comment_count FROM article WHERE id = ?", id);
        assertThat(((Number) row.get("view_count")).intValue()).isEqualTo(view);
        assertThat(((Number) row.get("like_count")).intValue()).isEqualTo(like);
        assertThat(((Number) row.get("collect_count")).intValue()).isEqualTo(collect);
        assertThat(((Number) row.get("comment_count")).intValue()).isEqualTo(comment);
    }

    private List<Long> idsOf(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : array) {
            ids.add(n.path("id").asLong());
        }
        return ids;
    }

    private Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private String encode(String value) throws Exception {
        return value;
    }
}