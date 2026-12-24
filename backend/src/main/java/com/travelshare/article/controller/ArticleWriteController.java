package com.travelshare.article.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.article.dto.ArticleSaveRequest;
import com.travelshare.article.service.ArticleWriteService;
import com.travelshare.article.vo.ArticleWriteVO;
import com.travelshare.common.LoginUserContext;
import com.travelshare.common.Result;

/**
 * 作者侧攻略写接口（FR-ART-01 / FR-ART-05）。
 *
 * <p>路径前缀 {@code /api/article}，写方法全部为登录档（JwtInterceptor 统一校验）；当前作者取自
 * {@link LoginUserContext#requireUserId()}，不接受前端传入 userId。
 */
@RestController
@RequestMapping("/api/article")
public class ArticleWriteController {

    private final ArticleWriteService articleWriteService;

    public ArticleWriteController(ArticleWriteService articleWriteService) {
        this.articleWriteService = articleWriteService;
    }

    /** 发布攻略：action=DRAFT 存草稿 / action=SUBMIT 组合提交直达待审。 */
    @PostMapping
    public Result<ArticleWriteVO> create(@RequestBody ArticleSaveRequest request) {
        return Result.ok(articleWriteService.create(LoginUserContext.requireUserId(), request));
    }

    /** 编辑攻略：存草稿（覆盖编辑即撤回 / 驳回或下架后重编辑）或组合提交。 */
    @PutMapping("/{id}")
    public Result<ArticleWriteVO> update(@PathVariable Long id, @RequestBody ArticleSaveRequest request) {
        return Result.ok(articleWriteService.update(LoginUserContext.requireUserId(), id, request));
    }

    /** 快捷提交审核：无请求体，供「我的发布」列表一键提交，对库内现有数据做提交档校验。 */
    @PutMapping("/{id}/submit")
    public Result<ArticleWriteVO> submit(@PathVariable Long id) {
        return Result.ok(articleWriteService.quickSubmit(LoginUserContext.requireUserId(), id));
    }

    /** 作者逻辑删除自己的攻略（pending 锁定拒绝；不动 status 列）。 */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        articleWriteService.delete(LoginUserContext.requireUserId(), id);
        return Result.ok();
    }
}