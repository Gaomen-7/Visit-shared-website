package com.travelshare.admin.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.travelshare.account.entity.User;
import com.travelshare.account.mapper.UserMapper;
import com.travelshare.admin.dto.UserPageQuery;
import com.travelshare.admin.vo.AdminUserCardVO;
import com.travelshare.common.BizException;
import com.travelshare.common.PageResult;
import com.travelshare.common.TokenRegistry;

/**
 * 后台用户治理：分页巡查、禁用/启用、重置密码、角色分配（spec 实现定案 #4）。
 *
 * <p>账号治理与内容治理分离：禁用只影响登录，不影响该用户已通过攻略的前台可见性。
 * 自保护：管理员对自身执行四类动作一律 400；自身重置密码引导走个人中心。
 */
@Service
public class AdminUserService {

    public static final String DEFAULT_PASSWORD = "123456";

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final String ROLE_USER = "USER";
    private static final String ROLE_ADMIN = "ADMIN";

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenRegistry tokenRegistry;

    public AdminUserService(UserMapper userMapper, PasswordEncoder passwordEncoder, TokenRegistry tokenRegistry) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.tokenRegistry = tokenRegistry;
    }

    public PageResult<AdminUserCardVO> page(UserPageQuery query) {
        normalize(query);

        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null) {
            String keyword = query.getKeyword();
            wrapper.and(w -> w.like(User::getUsername, keyword).or().like(User::getNickname, keyword));
        }
        if (query.getRole() != null) {
            wrapper.eq(User::getRole, query.getRole());
        }
        if (query.getStatus() != null) {
            wrapper.eq(User::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(User::getCreateTime).orderByDesc(User::getId);

        IPage<User> result = userMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        List<AdminUserCardVO> records = result.getRecords().stream()
                .map(this::toVO)
                .collect(Collectors.toList());
        return new PageResult<>(records, result.getTotal(), result.getPages());
    }

    /**
     * 禁用 / 启用。禁用后登录被拒，且该用户全部在途 token 立即 401（FR-CACHE-01）；
     * 启用不做黑名单撤销——被禁用的 token 已作废，恢复后重新登录即可。
     */
    @Transactional
    public void changeStatus(Long operatorId, Long userId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(400, "status 只支持 1 启用 / 0 禁用");
        }
        requireNotSelf(operatorId, userId, "不能对自己执行禁用 / 启用");
        requireUser(userId);
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getStatus, status));
        if (status == 0) {
            tokenRegistry.invalidateAll(userId);
        }
    }

    /** 重置为固定默认密码；结果带回前端供反馈明示。重置后该用户全部在途 token 立即 401（FR-CACHE-01）。 */
    @Transactional
    public String resetPassword(Long operatorId, Long userId) {
        requireUserId(userId);
        if (userId.equals(operatorId)) {
            throw new BizException(400, "请前往个人中心修改自己的密码");
        }
        requireUser(userId);
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getPassword, passwordEncoder.encode(DEFAULT_PASSWORD)));
        tokenRegistry.invalidateAll(userId);
        return DEFAULT_PASSWORD;
    }

    /** 角色分配：仅 USER / ADMIN 两值，管理员仅经此产生。 */
    @Transactional
    public void changeRole(Long operatorId, Long userId, String role) {
        String normalized = role == null ? null : role.trim();
        if (!ROLE_USER.equals(normalized) && !ROLE_ADMIN.equals(normalized)) {
            throw new BizException(400, "role 只支持 USER 或 ADMIN");
        }
        requireNotSelf(operatorId, userId, "不能对自己执行角色变更");
        requireUser(userId);
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getRole, normalized));
    }

    private void normalize(UserPageQuery query) {
        if (query.getPageNum() == null) {
            query.setPageNum(1);
        }
        if (query.getPageSize() == null) {
            query.setPageSize(DEFAULT_PAGE_SIZE);
        }
        if (query.getPageNum() < 1) {
            throw new BizException(400, "pageNum 必须大于等于 1");
        }
        if (query.getPageSize() < 1) {
            throw new BizException(400, "pageSize 必须大于等于 1");
        }
        if (query.getPageSize() > MAX_PAGE_SIZE) {
            query.setPageSize(MAX_PAGE_SIZE);
        }

        query.setKeyword(trimToNull(query.getKeyword()));
        String role = trimToNull(query.getRole());
        if (role != null && !ROLE_USER.equals(role) && !ROLE_ADMIN.equals(role)) {
            throw new BizException(400, "role 只支持 USER 或 ADMIN");
        }
        query.setRole(role);
        if (query.getStatus() != null && (query.getStatus() != 0 && query.getStatus() != 1)) {
            throw new BizException(400, "status 只支持 1 启用 / 0 禁用");
        }
    }

    private void requireUserId(Long userId) {
        if (userId == null) {
            throw new BizException(400, "缺少用户 id");
        }
    }

    private void requireNotSelf(Long operatorId, Long userId, String message) {
        requireUserId(userId);
        if (userId.equals(operatorId)) {
            throw new BizException(400, message);
        }
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        return user;
    }

    private AdminUserCardVO toVO(User user) {
        return new AdminUserCardVO(user.getId(), user.getUsername(), user.getNickname(),
                user.getRole(), user.getStatus(), user.getCreateTime());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
