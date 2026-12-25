package com.travelshare.user.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.user.service.UserCenterService;
import com.travelshare.user.vo.UserArticleVO;
import com.travelshare.user.vo.UserCommentVO;
import com.travelshare.user.vo.UserRecordVO;

/**
 * 个人中心四列表接口（登录档：/api/user/** 由 JwtInterceptor 统一拦截，游客 401，无需改白名单）。
 *
 * <p>当前用户 id 一律取自 {@link LoginUserContext#requireUserId()}，不接收任何客户端 userId 参数。
 * 接口路径与 Query 参数严格对齐方案 §8.3：
 * <ul>
 *   <li>GET /api/user/article/page?pageNum&amp;pageSize&amp;status — 我的发布（FR-USER-04）；</li>
 *   <li>GET /api/user/like/page?pageNum&amp;pageSize — 我的点赞（FR-USER-05）；</li>
 *   <li>GET /api/user/collect/page?pageNum&amp;pageSize — 我的收藏（FR-USER-05）；</li>
 *   <li>GET /api/user/comment/page?pageNum&amp;pageSize — 我的评论记录（FR-USER-05）。</li>
 * </ul>
 * 既有 /api/user/profile（GET/PUT）与 /api/user/password（PUT）仍由 M1 UserController 提供，未改动。
 */
@RestController
@RequestMapping("/api/user")
public class UserCenterController {

    private final UserCenterService userCenterService;

    public UserCenterController(UserCenterService userCenterService) {
        this.userCenterService = userCenterService;
    }

    @GetMapping("/article/page")
    public Result<PageResult<UserArticleVO>> myArticles(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) Integer status) {
        return Result.ok(userCenterService.pageMyArticles(LoginUserContext.requireUserId(), pageNum, pageSize,
                status));
    }

    @GetMapping("/like/page")
    public Result<PageResult<UserRecordVO>> myLikes(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(userCenterService.pageMyLikes(LoginUserContext.requireUserId(), pageNum, pageSize));
    }

    @GetMapping("/collect/page")
    public Result<PageResult<UserRecordVO>> myCollects(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(userCenterService.pageMyCollects(LoginUserContext.requireUserId(), pageNum, pageSize));
    }

    @GetMapping("/comment/page")
    public Result<PageResult<UserCommentVO>> myComments(@RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(userCenterService.pageMyComments(LoginUserContext.requireUserId(), pageNum, pageSize));
    }
}