# TravelShare · 旅游攻略分享网站（毕业设计）

![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7.18-6DB33F?logo=springboot&logoColor=white)
![Vue](https://img.shields.io/badge/Vue-3.5-42B883?logo=vue.js&logoColor=white)
![TypeScript](https://img.shields.io/badge/TypeScript-5.6-3178C6?logo=typescript&logoColor=white)
![Vite](https://img.shields.io/badge/Vite-5.4-646CFF?logo=vite&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-5.0-DC382D?logo=redis&logoColor=white)
![ECharts](https://img.shields.io/badge/ECharts-6.1-AA344D?logo=apacheecharts&logoColor=white)

一个前后端分离的旅游攻略分享网站：游客浏览与检索攻略，作者通过「草稿 → 待审 → 已通过 / 已驳回 → 已下架」五态流程发布内容，管理员负责审核治理与数据看板。项目为完整可运行的毕业设计成品，含 Redis 热点缓存、ECharts 数据可视化、Knife4j 接口文档与验收级测试基线。

> 当前最新完整实现位于 `feature/p1-enhancement` 分支（封版标签 `v1.1.0-p1`）；`v1.0.0-p0` 为 P0 冻结基线。

## 功能特性

- **游客浏览**：首页轮播 / 热门目的地 / 热门与最新攻略；攻略列表支持关键词、目的地、标签、花费区间筛选与排序分页；攻略详情（浏览量原子自增）、目的地聚合页、标签页、一级评论浏览。
- **账号与鉴权**：注册 / 登录，JWT 三档鉴权（公开 / 登录 / `ADMIN`）；个人资料编辑、改密、头像上传；管理员禁用账号后旧 JWT 即时 401 踢下线，无需等待令牌过期。
- **作者创作**：攻略五态状态机（草稿、待审、已通过、已驳回、已下架）；富文本经 Jsoup 白名单清洗防 XSS 并抽取纯文本摘要；作者编辑态只读详情不增加浏览量；编辑已通过攻略自动回退待审。
- **互动能力**：点赞 / 取消点赞、收藏 / 取消收藏、一级评论，计数与明细解耦，支持幂等与并发安全。
- **后台治理**：攻略审核通过 / 驳回、违规下架 / 恢复上架；用户启用 / 禁用；目的地、标签、轮播图 CRUD；评论治理。
- **数据看板**：总览指标 + ECharts 四图（近 N 天新增趋势、攻略五态分布、热门目的地 TOP 8、热门标签 TOP 10），支持 7 天 / 30 天切换。
- **性能与降级**：本地 Redis 热点缓存（首页 4 区块 + 看板），Cache-Aside + 写后主动失效 + Fail-Open 降级——Redis 不可用时接口自动回源数据库，核心功能不受影响。
- **接口文档**：Knife4j 在线文档 `/doc.html`。

## 技术栈

| 层次 | 技术选型 |
| --- | --- |
| 后端框架 | Java 17、Spring Boot 2.7.18、MyBatis-Plus 3.5.3.2、Maven Wrapper |
| 数据库 / 缓存 | MySQL 8.0（端口 3307，库 `travel_share`）、Redis 5.0（Lettuce，DB0 开发 / DB1 测试） |
| 安全与鉴权 | JJWT 0.11.5、spring-security-crypto（BCrypt）、Jsoup 1.17.2（富文本白名单） |
| 接口文档 | Knife4j 4.4.0（OpenAPI 3） |
| 前端框架 | Vue 3.5、TypeScript、Vite 5.4、Vue Router 4、Pinia 2 |
| UI 与可视化 | Element Plus 2.9、Axios、ECharts 6.1 |
| 测试 | JUnit 5 真实集成测试（133 条）、Vitest + MSW（27 条） |

## 目录结构

```text
Visit-shared-website/
├─ backend/                         # Spring Boot 后端（8080）
│  ├─ src/main/java/com/travelshare/
│  │  ├─ account/                   # 个人信息、改密、头像
│  │  ├─ admin/                     # 后台审核、用户/内容治理、统计看板
│  │  ├─ article/                   # 攻略五态状态机、列表详情、XSS 清洗
│  │  ├─ auth/                      # 注册登录、JWT 过滤器、三档鉴权、禁用守卫
│  │  ├─ cache/                     # Redis 热点缓存（CacheKey / CacheService）
│  │  ├─ carousel/ destination/ tag/ file/ interact/ user/
│  │  └─ common/                    # 统一 Result、异常、分页、拦截器
│  ├─ src/main/resources/
│  │  ├─ application.yml            # 端口、MySQL、Redis、JWT、上传配置
│  │  ├─ schema.sql / seed.sql      # 建表脚本与验收级演示数据
│  │  └─ mapper/                    # MyBatis-Plus Mapper XML
│  ├─ uploads/seed/                 # 演示图包（36 张 JPG）
│  └─ src/test/java/                # 133 条集成 / 单元测试
├─ frontend/                        # Vue 3 + TS 前端（5173）
│  ├─ src/api/ stores/ router/ views/ components/ utils/
│  └─ src/**/*.spec.ts              # Vitest + MSW 前端测试（27 条）
├─ docs/                            # 需求、概要设计、环境、ADR、交接与答辩手册
├─ scripts/generate_seed_images.py  # 演示图生成脚本
├─ AGENTS.md / GLOSSARY.md          # 项目协作规范与术语表
└─ README.md
```

## 快速开始

### 1. 环境要求

- JDK 17（示例：`D:\dev-tools\jdk17`）
- MySQL 8.0（示例：`D:\dev-tools\mysql-8.0`，端口 3307，`root / Travel@2026`，库 `travel_share`）
- Redis 5.0（示例：`D:\dev-tools\redis`，`127.0.0.1:6379`；未启动时系统自动 Fail-Open 降级）
- Node.js 22+ 与 pnpm（`corepack enable` 后可 `corepack pnpm`）

### 2. 初始化数据（可重复执行，幂等重置）

（在项目根目录执行）

```powershell
# 建表 + 写入演示数据（7 用户 / 8 目的地 / 10 标签 / 19 攻略 / 10 评论 / 47 点赞 / 43 收藏 / 4 轮播）
& 'D:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -u root -pTravel@2026 `
    --default-character-set=utf8mb4 travel_share -e "source backend/src/main/resources/db/schema.sql"
& 'D:\dev-tools\mysql-8.0\bin\mysql.exe' -h 127.0.0.1 -P 3307 -u root -pTravel@2026 `
    --default-character-set=utf8mb4 travel_share -e "source backend/src/main/resources/db/seed.sql"

# 清空开发缓存（Redis DB0，可选）
& 'D:\dev-tools\redis\redis-cli.exe' -h 127.0.0.1 -p 6379 -n 0 FLUSHDB
```

### 3. 启动后端（http://localhost:8080，在项目根目录执行）

```powershell
$env:JAVA_HOME = "D:\dev-tools\jdk17"
cd backend
.\mvnw.cmd -B spring-boot:run
```

- 接口文档：<http://localhost:8080/doc.html>
- 上传文件访问：`/uploads/**`

### 4. 启动前端（http://localhost:5173，在项目根目录执行）

```powershell
cd frontend
corepack pnpm install
corepack pnpm dev
```

Vite 开发服务器监听 `5173`（`strictPort`），并将 `/api` 与 `/uploads` 代理到 `http://localhost:8080`。

### 5. 演示账号

| 用户名 | 密码 | 角色 | 状态 | 演示用途 |
| --- | --- | --- | --- | --- |
| `admin` | `admin123` | ADMIN | 启用 | 后台审核、用户/内容治理、ECharts 数据看板 |
| `xiaohai` | `123456` | USER | 启用 | 作者：海岛 / 亲子主题攻略（名下含 1 篇已下架演示攻略） |
| `muzi` | `123456` | USER | 启用 | 作者：古城 / 民宿主题攻略（名下含 1 篇待审攻略） |
| `lele` | `123456` | USER | 启用 | 作者：美食 / 亲子主题攻略（名下含 1 篇草稿） |
| `fengzi` | `123456` | USER | 启用 | 作者：美食 / 徒步主题攻略（名下含 1 篇已驳回攻略） |
| `youyou` | `123456` | USER | 启用 | 今日新注册用户（用于看板「今日新增」） |
| `banned01` | `123456` | USER | 禁用 | 验证禁用账号登录被拒 / 即时 401 踢下线 |

各账号的完整对照与演示说明见 [`backend/src/main/resources/db/seed.sql`](backend/src/main/resources/db/seed.sql) 顶部注释及 [`docs/defense_runbook.md`](docs/defense_runbook.md)。

## 测试与质量基线

```powershell
# 后端：133 条测试（真实 Spring Boot 随机端口 + MySQL travel_share_test + Redis DB1）
cd backend
$env:JAVA_HOME = "D:\dev-tools\jdk17"
.\mvnw.cmd test

# 前端：27 条测试（Vitest + MSW）
cd frontend
corepack pnpm test

# 前端类型检查与生产构建
corepack pnpm build
```

- 后端：**133 / 133** 通过（真实 HTTP 集成测试，覆盖鉴权、五态流转、XSS、并发、缓存命中与 Fail-Open、禁用即时踢下线等）。
- 前端：**4 个测试文件 27 / 27** 通过，`vue-tsc --noEmit && vite build` 零报错。
- 浏览器冒烟：Chromium 真机验证游客浏览、搜索、作者登录、管理员看板与禁用踢下线主链路。

> 说明：后端测试依赖本地 MySQL（库 `travel_share_test`）与 Redis（DB1），运行前请确认 3307 / 6379 端口服务已启动。

## 文档索引

| 文档 | 内容 |
| --- | --- |
| [`docs/defense_runbook.md`](docs/defense_runbook.md) | 答辩现场一键启动与自检手册（环境检查、数据复原、冒烟清单、应急兜底） |
| [`docs/SRS.md`](docs/SRS.md) | 软件需求规格说明 |
| [`docs/hld.md`](docs/hld.md) | 概要设计（架构、模块、接口与数据模型） |
| [`docs/FSR.md`](docs/FSR.md) | 功能规格与验收细则 |
| [`docs/DEV-ENVIRONMENT.md`](docs/DEV-ENVIRONMENT.md) | 开发环境说明 |
| [`docs/handoff_2026-12-25.md`](docs/handoff_2026-12-25.md) | 最近一轮任务交接与验收记录 |
| [`docs/adr/`](docs/adr/) | 架构决策记录（ADR） |

## 版本与分支

- `feature/p1-enhancement`：当前最新完整实现（P0 + P1），封版标签 **`v1.1.0-p1`**。
- `feature/auth-account`：P0 冻结基线分支（「认证与账号」模块），标签 **`v1.0.0-p0`**。
- P1 新增：Redis 热点缓存与禁用即时踢下线、ECharts 数据看板、验收级 seed 数据与 36 张演示图包、答辩启动手册。

## 关键词 / Topics

`spring-boot` · `vue3` · `typescript` · `vite` · `mysql` · `redis` · `mybatis-plus` · `element-plus` · `echarts` · `jwt` · `travel-website` · `graduation-project`