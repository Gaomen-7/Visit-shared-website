package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 票 02：审核工作台与 M2 闭环。
 * 三态列表、后台读路径（不计浏览量）、四条管理员边、非法迁移、理由留痕、M2 端到端。
 */
class ArticleAuditApiTest extends ArticleTestSupport {

    @Test
    void adminPageFiltersByStatus() throws Exception {
        long userId = registerWithToken("auditpage");
        long draft = insertWithStatus2(userId, "审核列表-草稿", DRAFT, null);
        long pending = insertWithStatus2(userId, "审核列表-待审", PENDING, null);
        long approved = insertWithStatus2(userId, "审核列表-通过", APPROVED, null);
        long rejected = insertWithStatus2(userId, "审核列表-驳回", REJECTED, "旧理由");
        long off = insertWithStatus2(userId, "审核列表-下架", OFF, "下架原因");

        List<Long> pendingIds = adminPageIds("?status=1");
        assertThat(pendingIds).containsExactly(pending);

        assertThat(adminPageIds("?status=2")).containsExactly(approved);
        assertThat(adminPageIds("?status=4")).containsExactly(off);
        // 不传 status = 审核工作台三态（待审 / 通过 / 下架），草稿与驳回不进后台列表。
        assertThat(adminPageIds("")).containsExactlyInAnyOrder(pending, approved, off)
                .doesNotContain(draft, rejected);
    }

    @Test
    void adminPagePaginationBaselineAndInvalidStatus() throws Exception {
        long userId = registerWithToken("auditpaging");
        for (int i = 1; i <= 12; i++) {
            insertWithStatus2(userId, String.format("审核分页-%02d", i), PENDING, null);
        }

        JsonNode data = adminPage("?status=1");
        assertThat(data.path("records").size()).isEqualTo(10);
        assertThat(data.path("total").asLong()).isEqualTo(12);
        assertThat(data.path("pages").asLong()).isEqualTo(2);

        assertThat(adminPage("?status=1&pageSize=100").path("records").size()).isEqualTo(12);
        assertErrorEnvelope(adminGet("/api/admin/article/page?status=9", adminToken()), 400);
        assertErrorEnvelope(adminGet("/api/admin/article/page?status=0", adminToken()), 400);
        // status=3（驳回）自 A1 修复起是合法筛选值，见 #adminPageFiltersByRejectedStatus。
        assertErrorEnvelope(adminGet("/api/admin/article/page?pageNum=0", adminToken()), 400);
    }

    /**
     * A1 修复：驳回态是审核工作台可筛选的第四态（只读档案），默认列表口径不受影响。
     */
    @Test
    void adminPageFiltersByRejectedStatus() throws Exception {
        long userId = registerWithToken("auditrejected");
        long pending = insertWithStatus2(userId, "驳回筛选-待审", PENDING, null);
        long rejected = insertWithStatus2(userId, "驳回筛选-驳回", REJECTED, "内容不合规");
        long off = insertWithStatus2(userId, "驳回筛选-下架", OFF, "下架原因");

        List<Long> rejectedIds = adminPageIds("?status=3");
        assertThat(rejectedIds).containsExactly(rejected);

        JsonNode data = adminPage("?status=3");
        assertThat(data.path("records").get(0).path("rejectReason").asText()).isEqualTo("内容不合规");

        // 默认队列口径不变：驳回态只显式出现，不进缺省三态治理列表。
        assertThat(adminPageIds("")).containsExactlyInAnyOrder(pending, off).doesNotContain(rejected);
    }

    @Test
    void adminDetailShowsContentAndReasonWithoutIncrementingViewCount() throws Exception {
        long userId = registerWithToken("auditdetail");
        long id = insertArticle(userId, 1L, "后台详情攻略", "<p>完整正文</p>", "完整正文",
                "/uploads/c.png", 3, 1000, REJECTED, "内容不合规", 0, 0, 0, 0, 0,
                "2026-10-01 09:00:00");

        ResponseEntity<String> response = adminGet("/api/admin/article/" + id, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(response).path("data");
        assertThat(data.path("content").asText()).contains("完整正文");
        assertThat(data.path("status").asInt()).isEqualTo(REJECTED);
        assertThat(data.path("rejectReason").asText()).isEqualTo("内容不合规");
        assertThat(jdbc.queryForObject("SELECT view_count FROM article WHERE id = ?", Integer.class, id))
                .isZero();
    }

    /**
     * 逻辑删除后，后台读路径、管理员迁移、作者编辑全部按不可见处理；
     * 条件更新的 {@code deleted = 0} 守卫保证任何迁移都不能把删除行复活。
     */
    @Test
    void deletedArticleIsInvisibleToAdminAndCannotBeResurrected() throws Exception {
        long userId = registerWithToken("deletedguard");
        long id = insertWithStatus2(userId, "删除后各路径均不可见", APPROVED, null);

        assertThat(deleteArticle(id, tokenOf(userId)).getStatusCodeValue()).isEqualTo(200);

        assertErrorEnvelope(adminGet("/api/admin/article/" + id, adminToken()), 404);
        assertErrorEnvelope(audit(id, "off", "删除后下架"), 404);
        assertErrorEnvelope(audit(id, "restore", null), 404);
        assertErrorEnvelope(putArticle(id, articleJson("saveDraft", "试图复活", 1L, List.of(1L),
                "/uploads/c.png", "正文", 3, 1000), tokenOf(userId)), 404);

        assertThat(jdbc.queryForObject("SELECT deleted FROM article WHERE id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(statusOf(id)).isEqualTo(APPROVED);
        assertThat(publicList("").path("total").asLong()).isZero();
    }

    @Test
    void approveMakesArticleImmediatelyVisible() throws Exception {
        long userId = registerWithToken("auditapprove");
        long id = insertWithStatus2(userId, "待审将通过", PENDING, null);

        assertThat(audit(id, "approve", null).getStatusCodeValue()).isEqualTo(200);
        assertThat(statusOf(id)).isEqualTo(APPROVED);
        assertThat(publicRecordIds(publicList(""))).containsExactly(id);
        assertThat(getWithToken("/api/article/" + id, null).getStatusCodeValue()).isEqualTo(200);
    }

    @Test
    void rejectRequiresReasonAndKeepsItForAuthor() throws Exception {
        long userId = registerWithToken("auditreject");
        long id = insertWithStatus2(userId, "待审将驳回", PENDING, null);

        assertErrorEnvelope(audit(id, "reject", null), 400);
        assertErrorEnvelope(audit(id, "reject", "   "), 400);
        assertThat(audit(id, "reject", "缺少目的地信息").getStatusCodeValue()).isEqualTo(200);

        assertThat(statusOf(id)).isEqualTo(REJECTED);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
                String.class, id)).isEqualTo("缺少目的地信息");
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);
    }

    @Test
    void offRequiresReasonAndHidesArticleImmediately() throws Exception {
        long userId = registerWithToken("auditoff");
        long id = insertWithStatus2(userId, "通过将下架", APPROVED, null);
        assertThat(publicRecordIds(publicList(""))).containsExactly(id);

        assertErrorEnvelope(audit(id, "off", null), 400);
        assertThat(audit(id, "off", "含广告导流").getStatusCodeValue()).isEqualTo(200);

        assertThat(statusOf(id)).isEqualTo(OFF);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
                String.class, id)).isEqualTo("含广告导流");
        assertThat(publicList("").path("total").asLong()).isZero();
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);
    }

    @Test
    void restoreClearsReasonAndRevealsArticle() throws Exception {
        long userId = registerWithToken("auditrestore");
        long id = insertWithStatus2(userId, "误杀将恢复", OFF, "误判下架");

        assertThat(audit(id, "restore", "忽略理由").getStatusCodeValue()).isEqualTo(200);
        assertThat(statusOf(id)).isEqualTo(APPROVED);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
                String.class, id)).isNull();
        assertThat(publicRecordIds(publicList(""))).containsExactly(id);
    }

/**
 * SRS §1.3 八条边全集的正向覆盖：每条边从该边的起始态出发走一次，断言落库终态、
 * 理由留痕与前台可见性。负向（边集外逐条拒绝）见
 * {@link #illegalTransitionsAreRejectedByTheEdgeTable()}。
 */
@Test
void allEightLegalEdgesAreAcceptedOneByOne() throws Exception {
    long userId = registerWithToken("auditedges");
    String token = tokenOf(userId);

    // 边① draft → pending（作者提交审核）
    long edge1 = insertWithStatus2(userId, "边1-草稿提交", DRAFT, null);
    assertThat(putArticle(edge1, articleJson("submit", "边1-草稿提交", 1L, List.of(1L),
            "/uploads/c.png", "<p>正文</p>", 3, 1000, DRAFT), token).getStatusCodeValue())
            .isEqualTo(200);
    assertThat(statusOf(edge1)).isEqualTo(PENDING);

    // 边② pending → approved（管理员通过，前台立即可见）
    long edge2 = insertWithStatus2(userId, "边2-待审通过", PENDING, null);
    assertThat(audit(edge2, "approve", null).getStatusCodeValue()).isEqualTo(200);
    assertThat(statusOf(edge2)).isEqualTo(APPROVED);
    assertThat(publicRecordIds(publicList(""))).contains(edge2);

    // 边③ pending → rejected（管理员驳回，理由留痕）
    long edge3 = insertWithStatus2(userId, "边3-待审驳回", PENDING, null);
    assertThat(audit(edge3, "reject", "边③驳回理由").getStatusCodeValue()).isEqualTo(200);
    assertThat(statusOf(edge3)).isEqualTo(REJECTED);
    assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
            String.class, edge3)).isEqualTo("边③驳回理由");

    // 边④ rejected → draft（作者编辑存草稿）
    long edge4 = insertWithStatus2(userId, "边4-驳回转草稿", REJECTED, "旧理由");
    assertThat(putArticle(edge4, articleJson("saveDraft", "边4-驳回转草稿", 1L, List.of(1L),
            "/uploads/c.png", "<p>正文</p>", 3, 1000, REJECTED), token).getStatusCodeValue())
            .isEqualTo(200);
    assertThat(statusOf(edge4)).isEqualTo(DRAFT);

    // 边⑤ approved → draft（编辑即撤回，前台立即不可见）
    long edge5 = insertWithStatus2(userId, "边5-通过转草稿", APPROVED, null);
    assertThat(putArticle(edge5, articleJson("saveDraft", "边5-通过转草稿", 1L, List.of(1L),
            "/uploads/c.png", "<p>正文</p>", 3, 1000, APPROVED), token).getStatusCodeValue())
            .isEqualTo(200);
    assertThat(statusOf(edge5)).isEqualTo(DRAFT);
    assertErrorEnvelope(getWithToken("/api/article/" + edge5, null), 404);

    // 边⑥ approved → off（管理员下架，理由留痕，前台立即不可见）
    long edge6 = insertWithStatus2(userId, "边6-通过下架", APPROVED, null);
    assertThat(audit(edge6, "off", "边⑥下架原因").getStatusCodeValue()).isEqualTo(200);
    assertThat(statusOf(edge6)).isEqualTo(OFF);
    assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
            String.class, edge6)).isEqualTo("边⑥下架原因");
    assertErrorEnvelope(getWithToken("/api/article/" + edge6, null), 404);

    // 边⑦ off → approved（恢复上架，理由清空，前台立即可见）
    long edge7 = insertWithStatus2(userId, "边7-下架恢复", OFF, "误判下架");
    assertThat(audit(edge7, "restore", null).getStatusCodeValue()).isEqualTo(200);
    assertThat(statusOf(edge7)).isEqualTo(APPROVED);
    assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
            String.class, edge7)).isNull();
    assertThat(publicRecordIds(publicList(""))).contains(edge7);

    // 边⑧ off → draft（作者编辑存草稿，与边④同构）
    long edge8 = insertWithStatus2(userId, "边8-下架转草稿", OFF, "旧原因");
    assertThat(putArticle(edge8, articleJson("saveDraft", "边8-下架转草稿", 1L, List.of(1L),
            "/uploads/c.png", "<p>正文</p>", 3, 1000, OFF), token).getStatusCodeValue())
            .isEqualTo(200);
    assertThat(statusOf(edge8)).isEqualTo(DRAFT);
    // 理由留痕按 SRS §1.3 补充语义 3 保留，作为作者重新编辑的输入；清理由只发生在 submit（边①）。
    assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?",
            String.class, edge8)).isEqualTo("旧原因");
}

    @Test
    void illegalTransitionsAreRejectedByTheEdgeTable() throws Exception {
        long userId = registerWithToken("auditillegal");
        long draft = insertWithStatus2(userId, "草稿不可通过", DRAFT, null);
        long rejected = insertWithStatus2(userId, "驳回不可直接通过", REJECTED, "理由");
        long pending = insertWithStatus2(userId, "待审不可下架", PENDING, null);
        long approved = insertWithStatus2(userId, "通过不可驳回", APPROVED, null);

        assertErrorEnvelope(audit(draft, "approve", null), 400);
        assertErrorEnvelope(audit(rejected, "approve", null), 400);
        assertErrorEnvelope(audit(pending, "off", "理由"), 400);
        assertErrorEnvelope(audit(approved, "reject", "理由"), 400);
        assertErrorEnvelope(audit(approved, "unknown", null), 400);
    }

    @Test
    void statusMismatchIsGuardedAsOptimisticLock() throws Exception {
        long userId = registerWithToken("auditoptimistic");
        long id = insertWithStatus2(userId, "重复通过", PENDING, null);
        assertThat(audit(id, "approve", null).getStatusCodeValue()).isEqualTo(200);

        ResponseEntity<String> second = audit(id, "approve", null);
        assertErrorEnvelope(second, 400);
        assertThat(body(second).path("message").asText()).isEqualTo("内容状态已变更，请刷新后重试");
    }

    @Test
    void m2VisibilityLoopEndToEnd() throws Exception {
        long userId = registerWithToken("m2loop");
        long id = publish(userId, validSubmitJson("M2 闭环攻略", "正文", "submit"), true);

        // 待审：前台列表 / 详情均不可见。
        assertThat(publicList("").path("total").asLong()).isZero();
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);

        // 通过：立刻可见。
        assertThat(audit(id, "approve", null).getStatusCodeValue()).isEqualTo(200);
        assertThat(publicRecordIds(publicList(""))).containsExactly(id);
        assertThat(getWithToken("/api/article/" + id, null).getStatusCodeValue()).isEqualTo(200);

        // 下架：立刻不可见。
        assertThat(audit(id, "off", "演示下架").getStatusCodeValue()).isEqualTo(200);
        assertThat(publicList("").path("total").asLong()).isZero();
        assertErrorEnvelope(getWithToken("/api/article/" + id, null), 404);
    }

    // ------------------------------------------------------------------- 工具

    private long insertWithStatus2(long userId, String title, int status, String reason) {
        return insertArticle(userId, 1L, title, "<p>正文</p>", "正文", "/uploads/c.png",
                3, 1000, status, reason, 0, 0, 0, 0, 0, "2026-10-01 09:00:00");
    }

    private JsonNode adminPage(String query) throws Exception {
        ResponseEntity<String> response = adminGet("/api/admin/article/page" + query, adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data");
    }

    private List<Long> adminPageIds(String query) throws Exception {
        List<Long> ids = new ArrayList<>();
        adminPage(query).path("records").forEach(node -> ids.add(node.path("id").asLong()));
        return ids;
    }

    private ResponseEntity<String> adminGet(String path, String token) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(bearerHeaders(token)), String.class);
    }
}
