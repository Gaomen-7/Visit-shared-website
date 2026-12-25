# 旅游攻略分享网站（毕业设计）

Spring Boot 2.7 + Vue 3 的旅游攻略分享网站。当前已交付「认证与账号」模块：注册、登录、JWT 鉴权三档、个人信息读写、头像上传、改密。

## 环境前置

- JDK **17**：`JAVA_HOME` 必须指向 `F:\dev-tools\jdk17`（命令行直接敲 `java` 可能是 18，构建与运行前请显式设置）。
- MySQL **8.0**：端口 **3307**，账号 `root` / `Travel@2026`，库 `travel_share`（utf8mb4 / utf8mb4_unicode_ci）。
- Node.js + pnpm（前端包管理器为 pnpm，锁文件只留 `pnpm-lock.yaml`）。

## 1. 建库（开发库与测试库执行同一份脚本）

在 `backend/` 目录下执行：

```powershell
& 'F:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -uroot -pTravel@2026 travel_share -e "source src/main/resources/db/schema.sql"
& 'F:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -uroot -pTravel@2026 travel_share -e "source src/main/resources/db/seed.sql"
```

- `schema.sql`：建 P0 全部 9 张表（`username` 唯一索引，大小写不敏感由排序规则保证）。
- `bootstrap.sql`：运行时引导种子，仅预置管理员 `admin` / `admin123`（BCrypt 密文）；测试库启动时自动加载这一份。
- `seed.sql`：验收级演示种子（覆盖 9 张表：7 个演示账号含 1 个禁用号、8 个目的地、10 个标签、19 篇五态攻略、点赞 / 收藏 / 一级评论与 4 条轮播），不挂 Spring 自动初始化，需按上面命令手动导入开发库 `travel_share`；脚本开头会 `TRUNCATE` 9 张表，可重复执行。顶部注释含全部账号的用户名 / 明文密码 / 角色 / 状态对照表。
- 测试库 `travel_share_test` 由测试启动时自动创建并执行 `schema.sql` + `bootstrap.sql`，不会污染开发库；`seed.sql` 由 `SeedSqlValidationTest` 在用例内自行执行并在结束后还原干净库。

## 2. 启动后端

```powershell
cd backend
$env:JAVA_HOME = "F:\dev-tools\jdk17"
.\mvnw.cmd -B -DskipTests package
& "$env:JAVA_HOME\bin\java.exe" -jar .\target\travel-share-backend-0.0.1-SNAPSHOT.jar
```

- 服务地址 `http://localhost:8080`。
- 接口文档（Knife4j）：`http://localhost:8080/doc.html`。
- 上传目录 `./uploads`（配置项 `app.upload-dir`），静态映射到 `/uploads/**`，只读公开访问。
- 演示图包：`backend/uploads/seed/` 随仓库提交（36 张 JPG，共约 1.4MB），与 `seed.sql` 中全部 `/uploads/seed/*` 引用一一对应，clone 后无需额外操作即可展示封面、目的地图、轮播与头像；如需重新生成：`python scripts/generate_seed_images.py`（依赖 Pillow，Windows 中文字体取自 `C:\Windows\Fonts`）。运行时用户上传的 `uploads/20*/` 仍由 `.gitignore` 忽略。

## 3. 启动前端

```powershell
cd frontend
pnpm install
pnpm dev
```

- 页面地址 `http://localhost:5173`。
- 开发代理：`/api` 与 `/uploads` 均转发到 `http://localhost:8080`（见 `vite.config.ts`）。

## 4. 代理与全链路验证

1. `http://localhost:5173/api/ping` 返回 `{"code":200,...}`（与直接打 8080 的 body 一致）。
2. 注册 → 登录 → 进入个人中心，能看到资料与头像。
3. 管理员 `admin` / `admin123` 登录后自动落到 `/admin` 占位页。
4. 未登录访问 `/user/profile` 被拦到 `/login?redirect=/user/profile`；登录后回跳。
5. 用普通用户 token 访问 `GET /api/admin/ping` 得到 **403**；管理员 token 得到 **200**；无 token 得到 **401**。

## 5. 自动化测试

```powershell
cd backend
$env:JAVA_HOME = "F:\dev-tools\jdk17"
.\mvnw.cmd -B test
```

- 后端：真实启动 + 真实 HTTP + 真 MySQL（`travel_share_test`），上传文件落在 `backend/target/test-uploads`。
- 前端：

```powershell
cd frontend
pnpm test
```

- 前端测试用 MSW 在网络层打桩，覆盖「401 清态跳登录并带来源路由」与「登录后按角色落地」。

## 目录速览

```
backend/   Spring Boot（com.travelshare：common / auth / account / file / admin）
frontend/  Vue 3 + TS + Pinia + Vue Router + Element Plus + Axios
docs/      FSR / SRS / GDD / HLD / ADR / 环境记录
```
