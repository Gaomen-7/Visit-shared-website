package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.dto.AdminArticleAuditRequest;
import com.travelshare.admin.dto.AdminArticleReasonRequest;
import com.travelshare.admin.service.AdminArticleService;
import com.travelshare.admin.vo.AdminArticleListVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 后台攻略审核与上下架治理（FR-AUDIT-01；ADMIN 档由 JwtInterceptor 统一校验）：
 * <ul>
 *   <li>GET  /api/admin/article/page — 五态全量分页（status / keyword / destinationId）</li>
 *   <li>GET  /api/admin/article/{id} — 任意未删状态详情，不累加浏览量</li>
 *   <li>PUT  /api/admin/article/audit — 边 ② 通过 / 边 ③ 驳回（方案 §8.2 定案路径）</li>
 *   <li>PUT  /api/admin/article/{id}/off-shelf — 边 ⑥ 违规下架</li>
 *   <li>PUT  /api/admin/article/{id}/restore — 边 ⑦ 恢复上架</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/admin/article")
public class AdminArticleAuditController {

    private final AdminArticleService adminArticleService;

    public AdminArticleAuditController(AdminArticleService adminArticleService) {
        this.adminArticleService = adminArticleService;
    }

    @GetMapping("/page")
    public Result<PageResult<AdminArticleListVO>> page(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long destinationId) {
        return Result.ok(adminArticleService.page(pageNum, pageSize, status, keyword, destinationId));
    }

    @GetMapping("/{id}")
    public Result<ArticleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(adminArticleService.detail(id));
    }

    @PutMapping("/audit")
    public Result<Void> audit(@RequestBody AdminArticleAuditRequest request) {
        adminArticleService.audit(request);
        return Result.ok();
    }

    @PutMapping("/{id}/off-shelf")
    public Result<Void> offShelf(@PathVariable Long id,
            @RequestBody(required = false) AdminArticleReasonRequest request) {
        adminArticleService.offShelf(id, request == null ? null : request.getRejectReason());
        return Result.ok();
    }

    @PutMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable Long id) {
        adminArticleService.restore(id);
        return Result.ok();
    }
}