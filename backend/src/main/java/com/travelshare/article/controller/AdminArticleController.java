package com.travelshare.article.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.dto.ArticleAuditRequest;
import com.travelshare.article.dto.ArticleManageQuery;
import com.travelshare.article.service.ArticleAuditService;
import com.travelshare.article.vo.AdminArticleCardVO;
import com.travelshare.article.vo.ArticleDetailVO;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;

/**
 * 后台审核工作台接口（ADMIN 档）：三态列表、内容查看、审核动作。
 */
@RestController
@RequestMapping("/api/admin/article")
public class AdminArticleController {

    private final ArticleAuditService auditService;

    public AdminArticleController(ArticleAuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/page")
    public Result<PageResult<AdminArticleCardVO>> page(ArticleManageQuery query) {
        return Result.ok(auditService.page(query));
    }

    @GetMapping("/{id}")
    public Result<ArticleDetailVO> detail(@PathVariable Long id) {
        return Result.ok(auditService.detail(id));
    }

    @PutMapping("/audit")
    public Result<Void> audit(@RequestBody ArticleAuditRequest request) {
        auditService.audit(request);
        return Result.ok();
    }
}
