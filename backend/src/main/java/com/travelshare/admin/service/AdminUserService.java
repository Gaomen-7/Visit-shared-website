package com.travelshare.admin.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.account.entity.User;
import com.travelshare.account.mapper.UserMapper;
import com.travelshare.admin.vo.AdminUserVO;
import com.travelshare.auth.service.DisabledAccountGuard;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;

/**
 * 后台用户管理（FR-ADMIN-USER-01：列表查询与启用 / 禁用）。
 *
 * <p>P1-3：禁用成功落库后写 Redis 禁用标记 {@code auth:disabled:{userId}}（TTL ≥ JWT 有效期），
 * 该用户所有在途未过期 JWT 在 JwtInterceptor 立即 401 踢下线；重新启用落库后清除标记恢复访问。
 * 登录拦截（AuthService.login 校验 status == 1）保持不变。
 * 自保护（GDD FR-ADMIN-USER-01）：禁止对自身执行启用 / 禁用。
 */
@Service
public class AdminUserService {

    private static final int STATUS_DISABLED = 0;
    private static final int STATUS_ENABLED = 1;

    private final UserMapper userMapper;
    private final DisabledAccountGuard disabledAccountGuard;

    public AdminUserService(UserMapper userMapper, DisabledAccountGuard disabledAccountGuard) {
        this.userMapper = userMapper;
        this.disabledAccountGuard = disabledAccountGuard;
    }

    /** 用户分页：未删用户；可按 keyword（用户名 / 昵称）与 status（0/1）筛选；VO 显式白名单不含 password。 */
    public PageResult<AdminUserVO> page(Integer pageNum, Integer pageSize, String keyword, Integer status) {
        if (status != null && status != STATUS_DISABLED && status != STATUS_ENABLED) {
            throw new BizException(400, "状态参数不合法");
        }
        String kw = keyword == null ? null : keyword.trim();
        LambdaQueryWrapper<User> query = Wrappers.<User>lambdaQuery()
                .eq(status != null, User::getStatus, status);
        if (StringUtils.hasText(kw)) {
            query.and(w -> w.like(User::getUsername, kw).or().like(User::getNickname, kw));
        }
        query.orderByDesc(User::getCreateTime).orderByDesc(User::getId);
        Page<User> page = new Page<>(PageResult.normalizePageNum(pageNum),
                PageResult.normalizePageSize(pageSize));
        IPage<AdminUserVO> result = userMapper.selectPage(page, query).convert(this::toVO);
        return PageResult.of(result);
    }

    /** 启用 / 禁用账号：status 仅 0 / 1；不可操作自身；目标不存在或已删 → 404。 */
    @Transactional
    public void updateStatus(Long currentAdminId, Long targetId, Integer status) {
        if (status == null || (status != STATUS_DISABLED && status != STATUS_ENABLED)) {
            throw new BizException(400, "账号状态仅支持 0（禁用）或 1（启用）");
        }
        if (currentAdminId != null && currentAdminId.equals(targetId)) {
            throw new BizException(400, "不可对自身账号执行启用/禁用操作");
        }
        User target = targetId == null ? null : userMapper.selectById(targetId);
        if (target == null) {
            throw new BizException(404, "用户不存在");
        }
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, targetId)
                .set(User::getStatus, status));
        if (status == STATUS_DISABLED) {
            disabledAccountGuard.markDisabledAfterCommit(targetId);
        } else {
            disabledAccountGuard.clearDisabledAfterCommit(targetId);
        }
    }

    private AdminUserVO toVO(User user) {
        AdminUserVO vo = new AdminUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setIntro(user.getIntro());
        vo.setRole(user.getRole());
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        vo.setUpdateTime(user.getUpdateTime());
        return vo;
    }
}