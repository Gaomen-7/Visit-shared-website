package com.travelshare.common;

import java.io.IOException;
import java.util.regex.Pattern;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelshare.auth.service.DisabledAccountGuard;

/**
 * 三档鉴权拦截器（HLD §4.2）：取 Token → 校验签名与有效期 → userId/role 入 ThreadLocal → 路径级角色判断。
 *
 * <p>规则：
 * <ul>
 *   <li>公开档：无 Token 放行；带有效 Token 同样填充上下文，无效 Token 按游客处理（已禁用账号按游客处理）。</li>
 *   <li>登录档：无 Token / 签名错 / 已过期 → 401；已禁用账号的未过期 Token → 401「账号已被禁用，请重新登录」（P1-3）。</li>
 *   <li>ADMIN 档：登录档之上要求 role = ADMIN，否则 403。</li>
 * </ul>
 *
 * <p>{@code /uploads/**} 不在 {@code /api/**} 下，天然不经过本拦截器——头像属公开呈现内容。
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    /** 攻略详情公开路径：仅 /api/article/{纯数字 id}。 */
    private static final Pattern ARTICLE_DETAIL_PATH = Pattern.compile("^/api/article/\\d+$");

    private static final String DISABLED_ACCOUNT_MESSAGE = "账号已被禁用，请重新登录";

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;
    /** 禁用账号守卫（P1-3）；纯单测旧构造器传 null 时等价于不启用禁用拦截。 */
    private final DisabledAccountGuard disabledAccountGuard;

    @Autowired
    public JwtInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper, DisabledAccountGuard disabledAccountGuard) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
        this.disabledAccountGuard = disabledAccountGuard;
    }

    /** 兼容既有纯单测（白名单用例）的二参构造：不做禁用检查。 */
    public JwtInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper) {
        this(jwtUtil, objectMapper, null);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = request.getRequestURI();
        String token = resolveToken(request);

        if (isPublicPath(path, request.getMethod())) {
            LoginUser loginUser = tryParse(token);
            // 已禁用账号的旧 Token 在公开档按游客处理（不填充登录上下文，也不 401）
            if (loginUser != null && !isDisabled(loginUser)) {
                LoginUserContext.set(loginUser);
            }
            return true;
        }

        LoginUser loginUser = tryParse(token);
        if (loginUser == null) {
            writeError(response, 401, "未登录或登录状态已失效");
            return false;
        }
        // P1-3：管理员禁用账号后旧 JWT 即时失效，未过期 token 也立即 401 踢下线
        if (isDisabled(loginUser)) {
            writeError(response, 401, DISABLED_ACCOUNT_MESSAGE);
            return false;
        }
        if (isAdminPath(path) && !loginUser.isAdmin()) {
            writeError(response, 403, "无权限访问该资源");
            return false;
        }

        LoginUserContext.set(loginUser);
        return true;
    }

    /**
     * 请求结束（含异常路径）无条件清空线程上下文，防止线程池复用串号。
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        LoginUserContext.clear();
    }

    private boolean isDisabled(LoginUser loginUser) {
        return disabledAccountGuard != null && disabledAccountGuard.isDisabled(loginUser.getUserId());
    }

    private LoginUser tryParse(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        try {
            return jwtUtil.parse(token);
        } catch (Exception e) {
            return null;
        }
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
    }

    /**
     * 公开档路径（HLD §4.2 权限档表 + §4.3 留白补齐）：
     * <ul>
     *   <li>{@code /api/ping}、{@code /api/auth/**}：任意方法；</li>
     *   <li>{@code GET /api/destination/**}、{@code GET /api/home/**}：前台只读取数；</li>
     *   <li>{@code GET /api/article/page} 与 {@code GET /api/article/{纯数字id}}：攻略列表与详情。
     *       精确匹配而非前缀放行，防止后续 {@code /api/article/*} 非公开 GET 路径绕过鉴权；</li>
     *   <li>{@code GET /api/comment}、{@code GET /api/comment/**}：评论区浏览；</li>
     *   <li>{@code GET /api/tag/list}：前台筛选器标签选项。</li>
     * </ul>
     */
    private boolean isPublicPath(String path, String method) {
        if ("/api/ping".equals(path)) {
            return true;
        }
        if (path.startsWith("/api/auth/")) {
            return true;
        }
        if (!"GET".equalsIgnoreCase(method)) {
            return false;
        }
        if (matchesPrefix(path, "/api/destination") || matchesPrefix(path, "/api/home")) {
            return true;
        }
        if ("/api/article/page".equals(path) || ARTICLE_DETAIL_PATH.matcher(path).matches()) {
            return true;
        }
        if (matchesPrefix(path, "/api/comment")) {
            return true;
        }
        return "/api/tag/list".equals(path);
    }

    private boolean matchesPrefix(String path, String prefix) {
        return prefix.equals(path) || path.startsWith(prefix + "/");
    }

    private boolean isAdminPath(String path) {
        return "/api/admin".equals(path) || path.startsWith("/api/admin/");
    }

    private void writeError(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(code);
        response.setCharacterEncoding("UTF-8");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
    }
}
