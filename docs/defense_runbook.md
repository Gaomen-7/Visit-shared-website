# 答辩现场启动与自检手册（TravelShare · v1.1.0-p1）

> 适用版本：`feature/p1-enhancement`（封版标签 `v1.1.0-p1`）。全部命令按本机 Windows PowerShell 实测路径与配置编写，账号与数据基线逐项对齐 `backend/src/main/resources/db/seed.sql`。
> 默认仓库根目录：`D:\Project\Visit-shared-website`。Redis 为手动后台进程，**机器重启后需重新拉起**。

---

## 1. 环境清单与前置检查

| 组件 | 版本 / 地址 | 位置 |
| --- | --- | --- |
| JDK | Temurin **17.0.21.1** | `D:\dev-tools\jdk17` |
| MySQL | **8.0.28**，`127.0.0.1:3307`，账号 `root` / `Travel@2026`，库 `travel_share` | `D:\dev-tools\mysql-8.0`（配置 `my.ini`） |
| Redis | **5.0.14.1**，`127.0.0.1:6379`（开发用 `database 0`，测试用 `database 1`） | `D:\dev-tools\redis`（配置 `travelshare-redis.conf`） |
| Node / pnpm | Node **v22.23.2** · `corepack pnpm` **12.30.1** | 全局可用 |

```powershell
# ① JDK 17（命令行默认 java 可能不是 17，构建/运行前必须显式设置 JAVA_HOME）
$env:JAVA_HOME = 'D:\dev-tools\jdk17'
& "$env:JAVA_HOME\bin\java.exe" -version        # 期望 openjdk version "17.0.21.1"

# ② MySQL 连通性检测（True = 已启动）
Test-NetConnection 127.0.0.1 -Port 3307 -InformationLevel Quiet
& 'D:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -u root -pTravel@2026 -e "SELECT VERSION();"
# 若上一步为 False：手动拉起 MySQL（后台运行，等 5~10 秒后再检测）
Start-Process -FilePath 'D:\dev-tools\mysql-8.0\bin\mysqld.exe' `
    -ArgumentList '--defaults-file=D:\dev-tools\mysql-8.0\my.ini' -WindowStyle Hidden

# ③ Redis 启动与检测（PONG = 正常）
Start-Process -FilePath 'D:\dev-tools\redis\redis-server.exe' `
    -ArgumentList 'D:\dev-tools\redis\travelshare-redis.conf' -WindowStyle Hidden
& 'D:\dev-tools\redis\redis-cli.exe' ping                 # 期望 PONG
& 'D:\dev-tools\redis\redis-cli.exe' info server | Select-String 'redis_version'   # 期望 5.0.14.1

# ④ Node / pnpm 版本（前端启动需要）
node -v                          # 期望 v22.23.2
corepack pnpm -v                 # 期望 12.30.1
```

`travelshare-redis.conf` 关键项：`bind 127.0.0.1`、`port 6379`、`databases 16`、`save ""`（不落盘）、`appendonly no`、`maxmemory 128mb`、`allkeys-lru`。

---

## 2. 答辩前 1 分钟数据复原（幂等重置）

在 `backend/` 目录执行（`source` 使用相对路径）：

```powershell
cd D:\Project\Visit-shared-website\backend

# 建表（IF NOT EXISTS，可重复执行）+ 重建验收级种子数据（脚本开头 TRUNCATE 9 张业务表后整体重建）
& 'D:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -u root -pTravel@2026 --default-character-set=utf8mb4 travel_share -e "source src/main/resources/db/schema.sql"
& 'D:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -u root -pTravel@2026 --default-character-set=utf8mb4 travel_share -e "source src/main/resources/db/seed.sql"

# 清空开发缓存（Redis DB0）
& 'D:\dev-tools\redis\redis-cli.exe' -n 0 FLUSHDB
```

核对复原基线（输出顺序：用户 / 攻略 / 评论 / 点赞 / 收藏 / 轮播）：

```powershell
& 'D:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -u root -pTravel@2026 -N travel_share `
  -e "SELECT (SELECT COUNT(*) FROM user),(SELECT COUNT(*) FROM article),(SELECT COUNT(*) FROM comment),(SELECT COUNT(*) FROM like_record),(SELECT COUNT(*) FROM collect_record),(SELECT COUNT(*) FROM carousel);"
# 期望：7	19	10	47	43	4
```

- 补充核对：攻略 1 的 `view_count` 恒为 **520**（`SELECT view_count FROM article WHERE id=1;`）；轮播 4 条中启用 3 条；演示图包 `backend/uploads/seed/` 共 36 张 JPG（随仓库提交，无需额外操作）。
- 重置后若后端已在运行且曾缓存旧数据，`FLUSHDB` 即清；若后端未启动则无影响。

---

## 3. 前后端启动与停止

### 3.1 启动后端（端口 8080）

```powershell
cd D:\Project\Visit-shared-website\backend
$env:JAVA_HOME = 'D:\dev-tools\jdk17'
.\mvnw.cmd -B spring-boot:run
```

另开一个 PowerShell 窗口核验：

```powershell
Invoke-RestMethod http://localhost:8080/api/ping     # 期望 code=200
Get-NetTCPConnection -State Listen -LocalPort 8080   # 有监听记录
```

- 接口文档（Knife4j）：`http://localhost:8080/doc.html`
- 备选启动方式（不依赖 mvn 插件常驻）：先 `.\mvnw.cmd -B -DskipTests package`，再 `& "$env:JAVA_HOME\bin\java.exe" -jar .\target\travel-share-backend-0.0.1-SNAPSHOT.jar`

### 3.2 启动前端（端口 5173）

```powershell
cd D:\Project\Visit-shared-website\frontend
corepack pnpm install      # 首次或换机执行；依赖已存在可跳过
corepack pnpm dev
```

- 页面地址：`http://localhost:5173`（`strictPort`，被占用会直接报错）
- 开发代理：`/api` 与 `/uploads` 均转发到 `http://localhost:8080`（见 `frontend/vite.config.ts`）

### 3.3 答辩结束干净停服（释放 8080 / 5173）

优先在各终端窗口 `Ctrl+C`；如窗口已关闭或端口残留：

```powershell
foreach ($p in 8080, 5173) {
  Get-NetTCPConnection -State Listen -LocalPort $p -ErrorAction SilentlyContinue |
    ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }
}
Start-Sleep -Seconds 2
(Get-NetTCPConnection -State Listen -LocalPort 8080, 5173 -ErrorAction SilentlyContinue | Measure-Object).Count
# 期望：0
```

收尾建议：停服后再执行一次第 2 节「数据复原」，恢复演示库与清空 Redis DB0。

---

## 4. 30 秒现场冒烟检查表（答辩前逐项打勾）

| 勾选 | 检查项 | 操作与期望 |
| --- | --- | --- |
| [ ] | 游客首页 | 打开 `http://localhost:5173/`（未登录或无痕窗口）：轮播 **3 张**（种子 4 条含 1 条停用）、热门目的地 **6 宫格**、最新发布 / 热门攻略卡片封面均为真实图（`/uploads/seed/*.jpg`），DevTools Network 无破图 / 无 `/uploads/seed/` 4xx |
| [ ] | 公开攻略详情 | 点任意攻略卡片进入 `/article/{id}`，游客可读；刷新一次浏览量 +1 |
| [ ] | 关键词搜索「海鲜」 | 进 `/articles`，搜索框输入「海鲜」→ 命中 **2 篇**：《三亚五日亲子自由行：亚龙湾与蜈支洲岛全攻略》《青岛海鲜市场避坑与加工全指南》 |
| [ ] | 作者登录：编辑不增浏览量 | 登录 `xiaohai / 123456` → 打开 `/article/1` 记下浏览量（基线 520）→ 点「编辑」进 `/article/1/edit`，表单回显标题 / 正文 / 标签 / 封面正常；退出编辑后再看 `/article/1` 或查库 `view_count` 仍为 **520**（编辑态只读详情不累加浏览量） |
| [ ] | 个人中心四列表 | 同账号进 `/user/profile`：我的发布 / 我的点赞 / 我的收藏 / 我的评论 四个列表均可加载且有数据（另有「资料与密码」页签） |
| [ ] | 管理员看板 4 图 | 登录 `admin / admin123` 自动进 `/admin`：**近 7 天新增趋势、攻略五态分布、热门目的地排行 TOP 8、热门标签使用排行 TOP 10** 共 4 个 ECharts 图正常渲染；点「30天 / 7天」趋势图切换刷新 |
| [ ] | Redis DB0 键生成验证 | 访问首页与看板后执行：`& 'D:\dev-tools\redis\redis-cli.exe' -n 0 KEYS 'travelshare:*'` → 应出现 `travelshare:home:carousel`、`travelshare:home:destination:hot`、`travelshare:home:article:latest`、`travelshare:home:article:hot`、`travelshare:admin:stats:overview`、`travelshare:admin:stats:charts:7`；`redis-cli -n 0 TTL travelshare:home:carousel` 应 > 0（约 300 秒内） |
| [ ] | 禁用账号即时踢下线 | ① 无痕窗口登录普通账号（如 `muzi / 123456`）并停在 `/user/profile`；② 管理员窗口进 `/admin/users`（用户管理）对该账号点「禁用」；③ 普通用户窗口刷新 `/user/profile` → 立刻跳回 `/login?redirect=/user/profile` 并提示「账号已被禁用，请重新登录」，localStorage token 已清空；`redis-cli -n 0 GET travelshare:auth:disabled:{userId}` 为 `1`；④ 管理员点「启用」后该账号可重新登录（演示后可顺手复原数据） |

---

## 5. 演示账号速查表（对齐 `seed.sql` 顶部注释）

| 用户名 | 明文密码 | 角色 | 状态 | 昵称 | 攻略归属 / 推荐演示用途 |
| --- | --- | --- | --- | --- | --- |
| `admin` | `admin123` | ADMIN | 启用(1) | 管理员 | 管理端全部功能：ECharts 看板、攻略审核 / 上下架、用户启用禁用（含禁用即时踢下线）、轮播 / 目的地 / 标签 / 评论治理；系统禁止对自身执行启用 / 禁用 |
| `xiaohai` | `123456` | USER | 启用(1) | 小海 | 作者（海岛 / 亲子主题）：5 篇已通过攻略 + 1 篇下架演示攻略《下架：某网红民宿实拍（图片侵权）》（id=19）；推荐用于「编辑已通过攻略验证不加浏览量（如 id=1 三亚）」 |
| `muzi` | `123456` | USER | 启用(1) | 木子 | 作者（古城 / 民宿主题）：4 篇已通过攻略 + **1 篇待审**《待审：厦门沙坡尾艺术西区打卡清单》（id=17）；推荐用于后台审核演示与被禁用踢下线演示（演示后记得启用） |
| `lele` | `123456` | USER | 启用(1) | 乐乐 | 作者（美食 / 亲子主题）：4 篇已通过攻略 + **1 篇草稿**《草稿：川西自驾环线五日规划中》（id=16）；推荐用于草稿 / 快捷提交审核演示 |
| `fengzi` | `123456` | USER | 启用(1) | 风子 | 作者（美食 / 徒步主题）：4 篇已通过攻略（含《青岛海鲜市场避坑与加工全指南》id=11）+ **1 篇驳回**《驳回：某低价一日游购物团体验》（id=18）；推荐用于驳回重编辑 / 重投演示与「海鲜」搜索 |
| `youyou` | `123456` | USER | 启用(1) | 悠悠 | **今日新注册用户**（看板「今日新增用户」= 1）；2 篇已通过攻略（杭州西湖 id=7、华山夜爬 id=12） |
| `banned01` | `123456` | USER | 禁用(0) | 违规演示号 | 演示禁用账号登录被拒：`POST /api/auth/login` 返回 400「该账号已被禁用，请联系管理员」；可在用户管理列表看到「已禁用」标识 |

> 明文密码仅用于答辩演示，库内为真实 BCrypt 密文；7 个账号均 `deleted=0`，其中 1 管理员 + 5 启用普通用户 + 1 禁用普通用户。攻略 19 篇 = 已通过(2) 15 篇 + 草稿(0)/待审(1)/已驳回(3)/已下架(4) 各 1 篇。

---

## 6. 答辩现场应急兜底方案

### 6.1 现场 Redis 未启动

**无需停演，直接继续。** 系统已内置两层降级：

1. **缓存层 Fail-Open**：`CacheService` 捕获 Redis 连接异常（`DataAccessException`）只打 `WARN` 日志——读缓存自动回源 MySQL 并跳过回填，写缓存 / 删除缓存 no-op，首页四区块与后台看板接口照常返回正确数据（只是每次查库，响应略慢）。
2. **禁用校验 DB 兜底**：`DisabledAccountGuard` 读 `auth:disabled:{userId}` 返回 `null`（Redis 异常）时自动回查 `user.status`，管理员禁用账号后旧 JWT 仍会立即 401 踢下线、被禁用账号登录仍 400。

现场也可以 15 秒内拉起 Redis（后端无需重启，Lettuce 自动重连，缓存自动恢复写入）：

```powershell
Start-Process -FilePath 'D:\dev-tools\redis\redis-server.exe' -ArgumentList 'D:\dev-tools\redis\travelshare-redis.conf' -WindowStyle Hidden
& 'D:\dev-tools\redis\redis-cli.exe' ping   # PONG
```

> 说明：Redis 未运行时后端日志出现 `RedisConnectionFailureException` / `Unable to connect to Redis` 的 WARN 属预期降级，不代表接口失败；若此前已禁用过账号，请在 Redis 拉起后确认 `auth:disabled:*` 标记或通过管理员「启用 → 禁用」重新写入标记（禁用状态本身已落库，安全不受影响）。

### 6.2 退回纯 P0 零 Redis 基线（极端兜底）

若现场环境完全不具备 Redis 或需要展示 P0 冻结版本：

```powershell
cd D:\Project\Visit-shared-website
git checkout v1.0.0-p0        # 切到 P0 封版标签（只读停留，返回用 git switch feature/p1-enhancement）
```

切换后按第 2 节重新导入 `schema.sql` + `seed.sql`（P0 与 P1 共用同一份表结构与种子），再按第 3 节启动前后端即可，**无需启动 Redis**。

退回 P0 的差异预期（提前告知，避免误判为故障）：

- 首页仅 4 区块只读 + 基础攻略列表 / 详情 + 点赞收藏评论 + 个人中心四列表，**无热点缓存**（无 `travelshare:*` 键）；
- 管理后台仅 `GET /api/admin/stats/overview` 基础看板（`/admin` 无 ECharts 四图与 7/30 天切换）；
- 禁用账号后旧 JWT 不即时失效（在途 token 至多 2h 随过期失效），登录拦截仍为 400。
- 答辩结束或需回到 P1 完整版本：`git switch feature/p1-enhancement`，重新执行第 2 节复原并启动 Redis。