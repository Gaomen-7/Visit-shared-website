package com.travelshare.account.record.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.common.LoginUserContext;
import com.travelshare.common.PageResult;
import com.travelshare.common.Result;
import com.travelshare.account.record.service.UserRecordService;
import com.travelshare.account.record.vo.CollectRecordVO;
import com.travelshare.account.record.vo.CommentRecordVO;
import com.travelshare.account.record.vo.LikeRecordVO;

/**
 * 个人中心三列表接口（登录档，{@code /api/user/**} 整档登录）：
 * 我的收藏、我的点赞、评论记录各自独立分页。
 *
 * <p>三个端点都只接受 pageNum / pageSize 两个参数；user_id 一律取 Token 解析值，
 * 端点不接受作者参数——「操作他人 id」在这条读路径上天然不可能（FR-USER-05）。
 */
@RestController
@RequestMapping("/api/user")
public class UserRecordController {

    private final UserRecordService userRecordService;

    public UserRecordController(UserRecordService userRecordService) {
        this.userRecordService = userRecordService;
    }

    @GetMapping("/collect/page")
    public Result<PageResult<CollectRecordVO>> collectPage(
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(userRecordService.collectPage(LoginUserContext.requireUserId(), pageNum, pageSize));
    }

    @GetMapping("/like/page")
    public Result<PageResult<LikeRecordVO>> likePage(
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(userRecordService.likePage(LoginUserContext.requireUserId(), pageNum, pageSize));
    }

    @GetMapping("/comment/page")
    public Result<PageResult<CommentRecordVO>> commentPage(
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return Result.ok(userRecordService.commentPage(LoginUserContext.requireUserId(), pageNum, pageSize));
    }
}
