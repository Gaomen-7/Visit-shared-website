package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelshare.article.dto.ArticleSaveRequest;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.article.mapper.ArticleTagMapper;
import com.travelshare.article.service.ArticleWriteService;
import com.travelshare.cache.CacheService;
import com.travelshare.common.BizException;
import com.travelshare.destination.mapper.DestinationMapper;
import com.travelshare.tag.mapper.TagMapper;

/**
 * 作者侧攻略写接口集成测试（FR-ART-01 / FR-ART-05 / GDD §0.1 五态状态机）。
 *
 * <p>覆盖：权限与越权、草稿/提交差分校验、组合提交、XSS 过滤与 content_text、pending 锁定、
 * 编辑即撤回与计数解耦、驳回/下架重投与理由留痕生命周期、快捷提交完整性拦截、
 * 逻辑删除不动状态机、乐观锁并发冲突。
 */
class ArticleWriteApiTest extends IntegrationTestBase {

    @Autowired
    private ArticleMapper articleMapper;

    // ------------------------------------------------------------------
    // 1. 权限与越权
    // ------------------------------------------------------------------

    @Test
    void permissionAndOwnershipBoundaries() throws Exception {
        String userA = registerAndLogin("authora", "123456");
        String userB = registerAndLogin("authorb", "123456");
        long dst = createDestination("权限测试目的地");
        long tag = createTag("权限标签");
        Map<String, Object> payload = submitPayload("权限测试", dst, tag);

        // 未登录：4 个写接口全部 401
        assertErrorEnvelope(postArticle(null, payload), 401);
        assertErrorEnvelope(putArticle(null, 1L, payload), 401);
        assertErrorEnvelope(submitArticle(null, 1L), 401);
        assertErrorEnvelope(deleteArticle(null, 1L), 401);

        long id = createDraft(userA, "甲的草稿");

        // 他人操作：编辑 / 快捷提交 / 删除全部 403
        assertErrorEnvelope(putArticle(userB, id, payload), 403);
        assertErrorEnvelope(submitArticle(userB, id), 403);
        assertErrorEnvelope(deleteArticle(userB, id), 403);

        // 不存在的 id → 404
        assertErrorEnvelope(putArticle(userA, 999999L, payload), 404);
        assertErrorEnvelope(submitArticle(userA, 999999L), 404);
        assertErrorEnvelope(deleteArticle(userA, 999999L), 404);

        // 本人删除草稿成功；已删记录不可复活，再操作一律 404
        assertThat(deleteArticle(userA, id).getStatusCodeValue()).isEqualTo(200);
        assertErrorEnvelope(putArticle(userA, id, payload), 404);
        assertErrorEnvelope(submitArticle(userA, id), 404);
        assertErrorEnvelope(deleteArticle(userA, id), 404);
    }

    // ------------------------------------------------------------------
    // 2. 差分校验（FR-ART-01）
    // ------------------------------------------------------------------

    @Test
    void draftMinimalAndSubmitDifferentialValidation() throws Exception {
        String token = registerAndLogin("draftuser", "123456");
        long dst = createDestination("差分目的地");
        long tag = createTag("差分标签");

        // 草稿最小要求：仅标题即可成功；status=0，四计数为 0
        ResponseEntity<String> draftResp = postArticle(token, draftPayload("  仅标题草稿  "));
        assertThat(draftResp.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(draftResp).path("data");
        long draftId = data.path("id").asLong();
        assertThat(data.path("status").asInt()).isEqualTo(0);
        assertThat(data.path("title").asText()).isEqualTo("仅标题草稿");
        assertThat(data.path("updateTime").asText()).isNotBlank();

        Map<String, Object> draftRow = jdbc.queryForMap(
                "SELECT status, deleted, view_count, like_count, collect_count, comment_count, "
                        + "destination_id, cover_img FROM article WHERE id = ?", draftId);
        assertThat(((Number) draftRow.get("status")).intValue()).isZero();
        assertThat(((Number) draftRow.get("deleted")).intValue()).isZero();
        for (String col : Arrays.asList("view_count", "like_count", "collect_count", "comment_count")) {
            assertThat(((Number) draftRow.get(col)).intValue()).isZero();
        }
        assertThat(draftRow.get("destination_id")).isNull();
        assertThat(draftRow.get("cover_img")).isNull();

        // 提交档差分：缺封面 / 缺目的地 / 缺标签 / 缺正文分别被 400 拦截
        Map<String, Object> noCover = submitPayload("缺封面", dst, tag);
        noCover.remove("coverImg");
        assertErrorEnvelope(postArticle(token, noCover), 400);

        Map<String, Object> noDest = submitPayload("缺目的地", dst, tag);
        noDest.remove("destinationId");
        assertErrorEnvelope(postArticle(token, noDest), 400);

        Map<String, Object> noTag = submitPayload("缺标签", dst, tag);
        noTag.put("tagIds", Collections.emptyList());
        assertErrorEnvelope(postArticle(token, noTag), 400);

        Map<String, Object> noContent = submitPayload("缺正文", dst, tag);
        noContent.put("content", "   ");
        assertErrorEnvelope(postArticle(token, noContent), 400);

        Map<String, Object> blankHtmlContent = submitPayload("空标签正文", dst, tag);
        blankHtmlContent.put("content", "<p><span>   </span></p>");
        assertErrorEnvelope(postArticle(token, blankHtmlContent), 400);

        // 非法 / 缺失 action
        Map<String, Object> badAction = submitPayload("非法动作", dst, tag);
        badAction.put("action", "PUBLISH");
        assertErrorEnvelope(postArticle(token, badAction), 400);

        Map<String, Object> missingAction = submitPayload("缺动作", dst, tag);
        missingAction.remove("action");
        assertErrorEnvelope(postArticle(token, missingAction), 400);

        // 标题 trim 后为空 / 超过 50
        assertErrorEnvelope(postArticle(token, draftPayload("   ")), 400);
        assertErrorEnvelope(postArticle(token, draftPayload("标".repeat(51))), 400);

        // 封面：外链 / 超长 / 非 /uploads/ 目录均 400
        Map<String, Object> extCover = submitPayload("外链封面", dst, tag);
        extCover.put("coverImg", "https://evil.example/a.jpg");
        assertErrorEnvelope(postArticle(token, extCover), 400);

        Map<String, Object> longCover = submitPayload("超长封面", dst, tag);
        longCover.put("coverImg", "/uploads/" + "a".repeat(250));
        assertErrorEnvelope(postArticle(token, longCover), 400);

        Map<String, Object> otherCover = submitPayload("非上传目录封面", dst, tag);
        otherCover.put("coverImg", "/other/a.jpg");
        assertErrorEnvelope(postArticle(token, otherCover), 400);

        // 正文原始长度 > 50000（提交档与草稿档）
        Map<String, Object> longContent = submitPayload("超长正文", dst, tag);
        longContent.put("content", "<p>" + "字".repeat(50000) + "</p>");
        assertErrorEnvelope(postArticle(token, longContent), 400);

        Map<String, Object> longDraftContent = draftPayload("草稿超长正文");
        longDraftContent.put("content", "a".repeat(50001));
        assertErrorEnvelope(postArticle(token, longDraftContent), 400);

        // days / cost 越界
        Map<String, Object> badDaysLow = submitPayload("天数越界下", dst, tag);
        badDaysLow.put("days", 0);
        assertErrorEnvelope(postArticle(token, badDaysLow), 400);

        Map<String, Object> badDaysHigh = submitPayload("天数越界上", dst, tag);
        badDaysHigh.put("days", 366);
        assertErrorEnvelope(postArticle(token, badDaysHigh), 400);

        Map<String, Object> badCostLow = submitPayload("花费越界下", dst, tag);
        badCostLow.put("cost", -1);
        assertErrorEnvelope(postArticle(token, badCostLow), 400);

        Map<String, Object> badCostHigh = submitPayload("花费越界上", dst, tag);
        badCostHigh.put("cost", 1000000);
        assertErrorEnvelope(postArticle(token, badCostHigh), 400);

        // 边界合法值可通过
        Map<String, Object> edgeOk = submitPayload("边界合法", dst, tag);
        edgeOk.put("days", 365);
        edgeOk.put("cost", 999999);
        assertThat(postArticle(token, edgeOk).getStatusCodeValue()).isEqualTo(200);

        // 正文纯文本为空但含至少一张合法图片 → 提交档允许
        Map<String, Object> imgOnly = submitPayload("图片正文", dst, tag);
        imgOnly.put("content", "<p><img src=\"/uploads/202612/body.jpg\" alt=\"图\"></p>");
        assertThat(postArticle(token, imgOnly).getStatusCodeValue()).isEqualTo(200);

        // 所有失败请求均未落库：仅 3 条合法记录
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(3L);
    }

    // ------------------------------------------------------------------
    // 2b. 标签与目的地引用校验 + 服务端去重
    // ------------------------------------------------------------------

    @Test
    void tagAndDestinationValidationAndDedupe() throws Exception {
        String token = registerAndLogin("validateuser", "123456");
        long dstOk = createDestination("有效目的地");
        long dstDeleted = createDestination("待删目的地");
        long tagA = createTag("标签A");
        long tagB = createTag("标签B");
        long tagC = createTag("标签C");
        long tagD = createTag("标签D");
        long tagDeleted = createTag("待删标签");

        // 超过 3 个标签：草稿档 / 提交档均 400
        Map<String, Object> draftFour = draftPayload("四个标签草稿");
        draftFour.put("tagIds", Arrays.asList(tagA, tagB, tagC, tagD));
        assertErrorEnvelope(postArticle(token, draftFour), 400);
        assertErrorEnvelope(postArticle(token, submitPayload("四个标签提交", dstOk, tagA, tagB, tagC, tagD)), 400);

        // 引用已逻辑删除的标签 → 400（两档）
        assertThat(deleteAdminResource("/api/admin/tag/" + tagDeleted).getStatusCodeValue()).isEqualTo(200);
        Map<String, Object> draftDeletedTag = draftPayload("引用已删标签草稿");
        draftDeletedTag.put("tagIds", Collections.singletonList(tagDeleted));
        assertErrorEnvelope(postArticle(token, draftDeletedTag), 400);
        assertErrorEnvelope(postArticle(token, submitPayload("引用已删标签提交", dstOk, tagDeleted)), 400);

        // 引用已逻辑删除的目的地 → 400（两档）
        assertThat(deleteAdminResource("/api/admin/destination/" + dstDeleted).getStatusCodeValue()).isEqualTo(200);
        Map<String, Object> draftDeletedDst = draftPayload("引用已删目的地草稿");
        draftDeletedDst.put("destinationId", dstDeleted);
        assertErrorEnvelope(postArticle(token, draftDeletedDst), 400);
        assertErrorEnvelope(postArticle(token, submitPayload("引用已删目的地提交", dstDeleted, tagA)), 400);

        // 不存在的目的地 / 标签 id → 400
        assertErrorEnvelope(postArticle(token, submitPayload("不存在目的地", 999999L, tagA)), 400);
        assertErrorEnvelope(postArticle(token, submitPayload("不存在标签", dstOk, 999999L)), 400);

        // 标签服务端去重：重复 tagA 只落 1 行
        ResponseEntity<String> ok = postArticle(token, submitPayload("去重提交", dstOk, tagA, tagA, tagB));
        assertThat(ok.getStatusCodeValue()).isEqualTo(200);
        long id = body(ok).path("data").path("id").asLong();
        List<Long> storedTags = jdbc.queryForList(
                "SELECT tag_id FROM article_tag WHERE article_id = ? ORDER BY tag_id", Long.class, id);
        assertThat(storedTags).containsExactly(tagA, tagB);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM article", Long.class)).isEqualTo(1L);
    }

    // ------------------------------------------------------------------
    // 3. 组合提交：首次发布 SUBMIT 直达待审
    // ------------------------------------------------------------------

    @Test
    void combinedSubmitCreatesPendingWithTags() throws Exception {
        String token = registerAndLogin("submituser", "123456");
        long userId = userIdOf("submituser");
        long dst = createDestination("组合提交目的地");
        long tagA = createTag("组合标签A");
        long tagB = createTag("组合标签B");

        ResponseEntity<String> resp = postArticle(token, submitPayload("组合提交攻略", dst, tagA, tagB, tagA));
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        JsonNode data = body(resp).path("data");
        long id = data.path("id").asLong();
        assertThat(id).isPositive();
        assertThat(data.path("status").asInt()).isEqualTo(1);
        assertThat(data.path("title").asText()).isEqualTo("组合提交攻略");
        assertThat(data.path("updateTime").asText()).isNotBlank();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT user_id, destination_id, status, reject_reason, deleted, view_count, like_count, "
                        + "collect_count, comment_count, days, cost FROM article WHERE id = ?", id);
        assertThat(((Number) row.get("user_id")).longValue()).isEqualTo(userId);
        assertThat(((Number) row.get("destination_id")).longValue()).isEqualTo(dst);
        assertThat(((Number) row.get("status")).intValue()).isEqualTo(1);
        assertThat(row.get("reject_reason")).isNull();
        assertThat(((Number) row.get("deleted")).intValue()).isZero();
        assertThat(((Number) row.get("days")).intValue()).isEqualTo(3);
        assertThat(((Number) row.get("cost")).intValue()).isEqualTo(1500);

        List<Long> storedTags = jdbc.queryForList(
                "SELECT tag_id FROM article_tag WHERE article_id = ? ORDER BY tag_id", Long.class, id);
        assertThat(storedTags).containsExactly(tagA, tagB);
    }

    // ------------------------------------------------------------------
    // 4. XSS 过滤与 content_text
    // ------------------------------------------------------------------

    @Test
    void xssSanitizationAndPlainText() throws Exception {
        String token = registerAndLogin("xssuser", "123456");
        long dst = createDestination("XSS目的地");
        long tag = createTag("XSS标签");

        Map<String, Object> payload = submitPayload("富文本清洗", dst, tag);
        payload.put("content", "<script>alert(1)</script><p><span class=\"a\">三亚攻略</span></p>");
        ResponseEntity<String> resp = postArticle(token, payload);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        long id = body(resp).path("data").path("id").asLong();

        Map<String, Object> row = jdbc.queryForMap("SELECT content, content_text FROM article WHERE id = ?", id);
        String content = (String) row.get("content");
        String contentText = (String) row.get("content_text");
        assertThat(content).doesNotContainIgnoringCase("script");
        assertThat(content).doesNotContain("alert(1)");
        assertThat(content).doesNotContain("class");
        assertThat(content).contains("三亚攻略");
        assertThat(contentText).isEqualTo("三亚攻略");
        assertThat(contentText).doesNotContain("span");
        assertThat(contentText).doesNotContain("class");
    }

    // ------------------------------------------------------------------
    // 5. pending 锁定
    // ------------------------------------------------------------------

    @Test
    void pendingLockBlocksEditSubmitDelete() throws Exception {
        String token = registerAndLogin("pendinguser", "123456");
        long dst = createDestination("待审目的地");
        long tag = createTag("待审标签");
        ResponseEntity<String> created = postArticle(token, submitPayload("待审攻略", dst, tag));
        assertThat(created.getStatusCodeValue()).isEqualTo(200);
        long id = body(created).path("data").path("id").asLong();

        Map<String, Object> edit = submitPayload("尝试编辑", dst, tag);
        edit.put("action", "DRAFT");
        ResponseEntity<String> editBlocked = putArticle(token, id, edit);
        assertErrorEnvelope(editBlocked, 400);
        assertThat(body(editBlocked).path("message").asText()).contains("待审核");

        assertErrorEnvelope(putArticle(token, id, submitPayload("尝试重投", dst, tag)), 400);

        ResponseEntity<String> submitBlocked = submitArticle(token, id);
        assertErrorEnvelope(submitBlocked, 400);
        assertThat(body(submitBlocked).path("message").asText()).contains("待审核");

        ResponseEntity<String> deleteBlocked = deleteArticle(token, id);
        assertErrorEnvelope(deleteBlocked, 400);
        assertThat(body(deleteBlocked).path("message").asText()).contains("待审核");

        Map<String, Object> row = jdbc.queryForMap("SELECT status, deleted, title FROM article WHERE id = ?", id);
        assertThat(((Number) row.get("status")).intValue()).isEqualTo(1);
        assertThat(((Number) row.get("deleted")).intValue()).isZero();
        assertThat(row.get("title")).isEqualTo("待审攻略");
    }

    // ------------------------------------------------------------------
    // 6. 编辑即撤回（边 ⑤）与计数解耦
    // ------------------------------------------------------------------

    @Test
    void editApprovedWithdrawsToDraftWithoutResettingCounters() throws Exception {
        String token = registerAndLogin("edituser", "123456");
        long dst = createDestination("撤回目的地");
        long tagOld = createTag("旧标签");
        long tagNew = createTag("新标签");

        long id = createFullDraft(token, dst, Collections.singletonList(tagOld));
        jdbc.update("UPDATE article SET status = 2, view_count = 50, like_count = 10, collect_count = 5, "
                + "comment_count = 3 WHERE id = ?", id);

        Map<String, Object> edit = submitPayload("编辑后的标题", dst, tagNew);
        edit.put("action", "DRAFT");
        edit.put("content", "<p>编辑后的正文</p>");
        ResponseEntity<String> resp = putArticle(token, id, edit);
        assertThat(resp.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(resp).path("data").path("status").asInt()).isZero();
        assertThat(body(resp).path("data").path("title").asText()).isEqualTo("编辑后的标题");

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, view_count, like_count, collect_count, comment_count, reject_reason, "
                        + "content_text FROM article WHERE id = ?", id);
        assertThat(((Number) row.get("status")).intValue()).isZero();
        assertThat(((Number) row.get("view_count")).intValue()).isEqualTo(50);
        assertThat(((Number) row.get("like_count")).intValue()).isEqualTo(10);
        assertThat(((Number) row.get("collect_count")).intValue()).isEqualTo(5);
        assertThat(((Number) row.get("comment_count")).intValue()).isEqualTo(3);
        assertThat(row.get("reject_reason")).isNull();
        assertThat(row.get("content_text")).isEqualTo("编辑后的正文");

        List<Long> storedTags = jdbc.queryForList(
                "SELECT tag_id FROM article_tag WHERE article_id = ?", Long.class, id);
        assertThat(storedTags).containsExactly(tagNew);
    }

    // ------------------------------------------------------------------
    // 7. 驳回 / 下架重投（边 ④ / ⑧ + 理由留痕生命周期）
    // ------------------------------------------------------------------

    @Test
    void rejectedAndOffShelfResubmitLifecycle() throws Exception {
        String token = registerAndLogin("rejectuser", "123456");
        long dst = createDestination("重投目的地");
        long tag = createTag("重投标签");

        // 驳回：PUT action=DRAFT 留痕，PUT /submit 置空
        long idA = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 3, reject_reason = '封面模糊' WHERE id = ?", idA);

        Map<String, Object> edit = submitPayload("驳回后编辑", dst, tag);
        edit.put("action", "DRAFT");
        ResponseEntity<String> drafted = putArticle(token, idA, edit);
        assertThat(drafted.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(drafted).path("data").path("status").asInt()).isZero();
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, idA))
                .isEqualTo("封面模糊");

        ResponseEntity<String> submitted = submitArticle(token, idA);
        assertThat(submitted.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(submitted).path("data").path("status").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, idA)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, idA)).isNull();

        // 驳回 → 组合重投（PUT action=SUBMIT：边 ④ + 边 ①）
        long idB = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 3, reject_reason = '图片违规' WHERE id = ?", idB);
        ResponseEntity<String> resubmitted = putArticle(token, idB, submitPayload("驳回后组合重投", dst, tag));
        assertThat(resubmitted.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(resubmitted).path("data").path("status").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, idB)).isNull();

        // 下架：PUT action=DRAFT 留痕（边 ⑧）
        long idC = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 4, reject_reason = '违规下架' WHERE id = ?", idC);
        Map<String, Object> offEdit = submitPayload("下架后编辑", dst, tag);
        offEdit.put("action", "DRAFT");
        ResponseEntity<String> offDrafted = putArticle(token, idC, offEdit);
        assertThat(offDrafted.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(offDrafted).path("data").path("status").asInt()).isZero();
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, idC))
                .isEqualTo("违规下架");

        // 下架 → 组合提交（PUT action=SUBMIT：边 ⑧ + 边 ①），旧理由置空
        long idD = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 4, reject_reason = '封面违规' WHERE id = ?", idD);
        ResponseEntity<String> offResubmitted = putArticle(token, idD, submitPayload("下架后组合提交", dst, tag));
        assertThat(offResubmitted.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(offResubmitted).path("data").path("status").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, idD)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, idD)).isNull();
    }

    // ------------------------------------------------------------------
    // 8. 快捷提交完整性拦截
    // ------------------------------------------------------------------

    @Test
    void quickSubmitValidatesStoredContent() throws Exception {
        String token = registerAndLogin("quickuser", "123456");
        long dst = createDestination("快捷提交目的地");
        long tag = createTag("快捷提交标签");

        // 仅标题草稿 → 400，一次性给出具体缺失项
        long minimalId = createDraft(token, "仅标题草稿");
        ResponseEntity<String> blocked = submitArticle(token, minimalId);
        assertErrorEnvelope(blocked, 400);
        assertThat(body(blocked).path("message").asText())
                .contains("封面").contains("目的地").contains("正文").contains("标签");

        // 缺标签的草稿 → 400，仅提示标签缺失
        Map<String, Object> noTag = submitPayload("缺标签草稿", dst);
        noTag.put("action", "DRAFT");
        ResponseEntity<String> noTagResp = postArticle(token, noTag);
        assertThat(noTagResp.getStatusCodeValue()).isEqualTo(200);
        long noTagId = body(noTagResp).path("data").path("id").asLong();
        ResponseEntity<String> noTagBlocked = submitArticle(token, noTagId);
        assertErrorEnvelope(noTagBlocked, 400);
        assertThat(body(noTagBlocked).path("message").asText()).contains("标签").doesNotContain("封面");

        // 全量合法的草稿 → 200 status=1
        long okId = createFullDraft(token, dst, Collections.singletonList(tag));
        ResponseEntity<String> ok = submitArticle(token, okId);
        assertThat(ok.getStatusCodeValue()).isEqualTo(200);
        assertThat(body(ok).path("data").path("status").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, okId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, okId)).isNull();

        // approved 攻略快捷提交 → 400
        long approvedId = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 2 WHERE id = ?", approvedId);
        assertErrorEnvelope(submitArticle(token, approvedId), 400);

        // rejected 攻略快捷提交 → 200 且置空旧理由
        long rejectedId = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 3, reject_reason = '旧理由' WHERE id = ?", rejectedId);
        ResponseEntity<String> rejectedOk = submitArticle(token, rejectedId);
        assertThat(rejectedOk.getStatusCodeValue()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM article WHERE id = ?", Integer.class, rejectedId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reject_reason FROM article WHERE id = ?", String.class, rejectedId))
                .isNull();
    }

    // ------------------------------------------------------------------
    // 9. 逻辑删除不动状态机，已删不可复活
    // ------------------------------------------------------------------

    @Test
    void logicDeleteKeepsStatusAndCannotRevive() throws Exception {
        String token = registerAndLogin("deleteuser", "123456");
        long dst = createDestination("删除目的地");
        long tag = createTag("删除标签");

        // approved 攻略删除：deleted=1，status 仍为 2
        long id = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 2 WHERE id = ?", id);
        assertThat(deleteArticle(token, id).getStatusCodeValue()).isEqualTo(200);

        Map<String, Object> row = jdbc.queryForMap("SELECT deleted, status FROM article WHERE id = ?", id);
        assertThat(((Number) row.get("deleted")).intValue()).isEqualTo(1);
        assertThat(((Number) row.get("status")).intValue()).isEqualTo(2);

        // 删除后再编辑 / 提交 / 删除全部 404（不可复活）
        Map<String, Object> edit = submitPayload("复活尝试", dst, tag);
        edit.put("action", "DRAFT");
        assertErrorEnvelope(putArticle(token, id, edit), 404);
        assertErrorEnvelope(submitArticle(token, id), 404);
        assertErrorEnvelope(deleteArticle(token, id), 404);

        // draft / rejected 同样可删且不动 status 列
        long draftId = createDraft(token, "可删草稿");
        assertThat(deleteArticle(token, draftId).getStatusCodeValue()).isEqualTo(200);
        Map<String, Object> draftRow = jdbc.queryForMap("SELECT deleted, status FROM article WHERE id = ?", draftId);
        assertThat(((Number) draftRow.get("deleted")).intValue()).isEqualTo(1);
        assertThat(((Number) draftRow.get("status")).intValue()).isZero();

        long rejectedId = createFullDraft(token, dst, Collections.singletonList(tag));
        jdbc.update("UPDATE article SET status = 3 WHERE id = ?", rejectedId);
        assertThat(deleteArticle(token, rejectedId).getStatusCodeValue()).isEqualTo(200);
        Map<String, Object> rejectedRow = jdbc.queryForMap(
                "SELECT deleted, status FROM article WHERE id = ?", rejectedId);
        assertThat(((Number) rejectedRow.get("deleted")).intValue()).isEqualTo(1);
        assertThat(((Number) rejectedRow.get("status")).intValue()).isEqualTo(3);
    }

    // ------------------------------------------------------------------
    // 10. 乐观锁并发冲突验证
    // ------------------------------------------------------------------

    @Test
    void optimisticLockRejectsStaleExpectedStatus() throws Exception {
        String token = registerAndLogin("lockuser", "123456");
        long userId = userIdOf("lockuser");
        long dst = createDestination("乐观锁目的地");
        long id = createDraft(token, "乐观锁草稿");

        // 实际 status=0，传入过期期望状态 1：三类条件更新受影响行数均为 0
        int contentAffected = articleMapper.updateContentWithExpectedStatus(id, userId, dst, "新标题",
                "<p>新正文</p>", "新正文", null, null, null, 0, 1);
        assertThat(contentAffected).isZero();

        int submitAffected = articleMapper.submitWithExpectedStatus(id, userId, 1);
        assertThat(submitAffected).isZero();

        int deleteAffected = articleMapper.logicDeleteWithExpectedStatus(id, userId, 1);
        assertThat(deleteAffected).isZero();

        // 库内记录未受任何影响
        Map<String, Object> row = jdbc.queryForMap("SELECT status, title, deleted FROM article WHERE id = ?", id);
        assertThat(((Number) row.get("status")).intValue()).isZero();
        assertThat(row.get("title")).isEqualTo("乐观锁草稿");
        assertThat(((Number) row.get("deleted")).intValue()).isZero();

        // 业务层：条件更新 affected=0 时抛出 400「内容状态已变更，请刷新后重试」
        ArticleMapper mockArticleMapper = mock(ArticleMapper.class);
        Article existing = new Article();
        existing.setId(100L);
        existing.setUserId(7L);
        existing.setStatus(0);
        existing.setTitle("旧标题");
        when(mockArticleMapper.selectById(100L)).thenReturn(existing);

        ArticleWriteService service = new ArticleWriteService(mockArticleMapper, mock(ArticleTagMapper.class),
                mock(DestinationMapper.class), mock(TagMapper.class), mock(CacheService.class));

        ArticleSaveRequest request = new ArticleSaveRequest();
        request.setAction("DRAFT");
        request.setTitle("新标题");

        BizException conflict = null;
        try {
            service.update(7L, 100L, request);
        } catch (BizException e) {
            conflict = e;
        }
        assertThat(conflict).isNotNull();
        assertThat(conflict.getCode()).isEqualTo(400);
        assertThat(conflict.getMessage()).isEqualTo("内容状态已变更，请刷新后重试");
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private long createDestination(String name) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/destination",
                "{\"name\":\"" + name + "\"}", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private long createTag(String name) throws Exception {
        ResponseEntity<String> response = postJson("/api/admin/tag",
                "{\"name\":\"" + name + "\"}", adminToken());
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private ResponseEntity<String> deleteAdminResource(String path) throws Exception {
        return rest.exchange(path, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(adminToken())), String.class);
    }

    private Map<String, Object> draftPayload(String title) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("action", "DRAFT");
        map.put("title", title);
        return map;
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

    private ResponseEntity<String> postArticle(String token, Object payload) throws Exception {
        return postJson("/api/article", objectMapper.writeValueAsString(payload), token);
    }

    private ResponseEntity<String> putArticle(String token, long id, Object payload) throws Exception {
        return putJson("/api/article/" + id, objectMapper.writeValueAsString(payload), token);
    }

    private ResponseEntity<String> submitArticle(String token, long id) {
        return rest.exchange("/api/article/" + id + "/submit", HttpMethod.PUT,
                new HttpEntity<>(bearerHeaders(token)), String.class);
    }

    private ResponseEntity<String> deleteArticle(String token, long id) {
        return rest.exchange("/api/article/" + id, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(token)), String.class);
    }

    private long createDraft(String token, String title) throws Exception {
        ResponseEntity<String> response = postArticle(token, draftPayload(title));
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }

    private long createFullDraft(String token, long destinationId, List<Long> tagIds) throws Exception {
        Map<String, Object> payload = submitPayload("完整草稿", destinationId, tagIds.toArray(new Long[0]));
        payload.put("action", "DRAFT");
        ResponseEntity<String> response = postArticle(token, payload);
        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        return body(response).path("data").path("id").asLong();
    }
}