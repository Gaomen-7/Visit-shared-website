package com.travelshare.common;

import java.io.IOException;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 三档鉴权拦截器（HLD §4.2）：取 Token → 查黑名单 → 校验签名与有效期 → userId/role 入 ThreadLocal → 路径级角色判断。
 *
 * <p>黑名单（FR-CACHE-01）命中即视为未登录，走既有 401 分支；Redis 降级时黑名单
 * 查询返回未命中，token 回到「至多 2h 自然过期」的 P0 口径。
 *
 * <p>规则：
 * <ul>
 *   <li>公开档：无 Token 放行；带有效 Token 同样填充上下文，无效 Token 按游客处理。</li>
 *   <li>登录档：无 Token / 签名错 / 已过期 → 401。</li>
 *   <li>ADMIN 档：登录档之上要求 role = ADMIN，否则 403。</li>
 * </ul>
 *
 * <p>{@code /uploads/**} 不在 {@code /api/**} 下，天然不经过本拦截器——头像属公开呈现内容。
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * 首页公开读接口：**逐条枚举**（fail-closed），不按 {@code /api/home/} 前缀放行。
     * 首页是全站流量最大的入口，前缀匹配是 fail-open（新增即公开），逐条枚举保证
     * home 前缀下新增的接口默认落到登录档（HLD §4.2）。
     */
    private static final Set<String> PUBLIC_HOME_PATHS = Set.of(
            "/api/home/carousel",
            "/api/home/article/hot",
            "/api/home/article/latest",
            "/api/home/destination/hot");

    private final JwtUtil jwtUtil;
    private final TokenRegistry tokenRegistry;
    private final ObjectMapper objectMapper;

    public JwtInterceptor(JwtUtil jwtUtil, TokenRegistry tokenRegistry, ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.tokenRegistry = tokenRegistry;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = request.getRequestURI();
        String token = resolveToken(request);

        if (isPublicPath(path, request.getMethod())) {
            LoginUser loginUser = tryParse(token);
            if (loginUser != null) {
                LoginUserContext.set(loginUser);
            }
            return true;
        }

        LoginUser loginUser = tryParse(token);
        if (loginUser == null) {
            writeError(response, 401, "未登录或登录状态已失效");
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

    private LoginUser tryParse(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        // 先查黑名单：被禁用 / 重置密码 / 改密作废的 token 与无效 token 同档（401）。
        if (tokenRegistry.isBlacklisted(token)) {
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

    private boolean isPublicPath(String path, String method) {
        if ("/api/ping".equals(path)) {
            return true;
        }
        if (path.startsWith("/api/auth/")) {
            return true;
        }
        if (path.startsWith("/api/destination/") || path.startsWith("/api/tag/")) {
            return true;
        }
        // 首页白名单逐条枚举（fail-closed）：只放行四条既有只读接口，新增的 home 接口默认需登录。
        if (PUBLIC_HOME_PATHS.contains(path) && "GET".equalsIgnoreCase(method)) {
            return true;
        }
        // /api/comment 读公开、写登录（HLD §4.2）：评论列表是公开详情页的一部分，游客可见。
        if (("/api/comment".equals(path) || path.startsWith("/api/comment/"))
                && "GET".equalsIgnoreCase(method)) {
            return true;
        }
        // /api/article 读路径公开、写路径需登录。
        return ("/api/article".equals(path) || path.startsWith("/api/article/"))
                && "GET".equalsIgnoreCase(method);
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
