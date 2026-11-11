# 开发环境记录（2026-10-29 安装）

毕设项目环境落地记录。改环境前先读本文；与 FSR 冲突时以本文为准（本文是环境现状的唯一事实源）。

## JDK 17（Temurin）

- 位置：`F:\dev-tools\jdk17`（zip 解压版，来自清华 TUNA 镜像 Adoptium 17.0.20.1）
- 机器级 `JAVA_HOME` = `F:\dev-tools\jdk17`（已实测：从注册表变量重建出的全新进程里就是该值）
- 改动前旧值：`JAVA_HOME` = `E:\space\09-tools\Jdk1.8`，还原用 [restore-env.ps1](F:\dev-tools\scripts\restore-env.ps1)（管理员 PowerShell 运行）
- ⚠️ **机器级 `Path` 里并没有 `%JAVA_HOME%\bin`**（2026-10-29 17:27 实测更正，原「Path 最前已追加」的记录不成立）：全新终端 `java -version` 仍是 **18.0.2**，`where java` 首命中 `C:\Program Files\Common Files\Oracle\Java\javapath\java.exe`；`E:\space\09-tools\Jdk1.8\bin` 仍在 Path 里（排在 javapath 之后）。
  - 结论：**靠 `JAVA_HOME` 的工具（`mvnw`、IDEA、Spring Boot 运行）拿到的是 17.0.20.1**；命令行直接敲 `java`/`javac` 拿到的是 Oracle 18 —— 别用命令行那份做构建判据
  - 命令行要用 17：全路径 `F:\dev-tools\jdk17\bin\java.exe -version`，或当前终端先 `set JAVA_HOME=F:\dev-tools\jdk17`
  - 待修（**未授权改动，仅记录**）：把 `%JAVA_HOME%\bin` 前置进机器级 `Path` 即可让 `java` 命令也回到 17；[restore-env.ps1](F:\dev-tools\scripts\restore-env.ps1) 中的旧 Path 是有意保留的原值，不要照它回滚
- ⚠️ 安装前已开着的终端/IDE 进程仍持有旧环境变量，**重启这些程序才生效**（IntelliJ IDEA 重启后建议在 Project Structure 里选 JDK 17）。本会话的 shell 实测继承到的 `JAVA_HOME` 还是 `E:\space\09-tools\Jdk1.8`，此时 `mvnw.cmd -v` 报 `Java version: 1.8.0_144` —— 见到 1.8 就是这个原因，不是安装失败

## MySQL 8.0.46

- 位置：`F:\dev-tools\mysql-8.0`（zip 版，官方 CDN 下载）；配置文件 `my.ini` 同目录；错误日志 `logs\error.log`
- Windows 服务名 **MySQL80**（开机自启），端口 **3307**（与老 MySQL 5.6 共存：5.6 服务名 MySQL、端口 3306，未动）
- 连接：`root` / `Travel@2026`（仅 root@localhost，本机开发用）；已建库 `travel_share`（utf8mb4 / utf8mb4_unicode_ci）；认证插件 caching_sha2_password → **JDBC 必须用 mysql-connector-j 8.x**
- ⚠️ PATH 里的 `mysql` 命令仍解析到老的 5.6 客户端；连 8.0 请用全路径：`F:\dev-tools\mysql-8.0\bin\mysql.exe -h127.0.0.1 -P3307 -uroot -p`
- 项目 JDBC URL：`jdbc:mysql://127.0.0.1:3307/travel_share?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true`

## Maven Wrapper（backend/）

> 2026-10-29 票 05 落地后追加三条实测：① `~/.m2/settings.xml` 里阿里云镜像 `https://maven.aliyun.com/repository/public` **直接访问返回 404**，但 `mvnw package` 实际下拉依赖**全部成功**（1 分钟拉完 Spring Boot 全家桶），记录不改，兜底备选 `https://repo1.maven.org/maven2/`（实测 200）；② 本会话 shell 继承的 `JAVA_HOME` 仍是 `E:\space\09-tools\Jdk1.8`，构建前须 `export JAVA_HOME=/f/dev-tools/jdk17`（或 PowerShell `$env:JAVA_HOME="F:\dev-tools\jdk17"`），否则 `mvnw` 报 `1.8.0_144`；③ 票 05 定案后端根包 `com.travelshare`、artifact `travel-share-backend`、Spring Boot 2.7.18，详见 [ADR 0001](adr/0001-工程骨架与工具链基线.md)。


- `backend\mvnw.cmd` + `.mvn\wrapper\`（wrapper 3.3.2）；Maven 发行版 3.8.8 经华为云镜像自动下载到 `~\.m2\wrapper\dists`
- `~\.m2\settings.xml` 已创建（原本不存在）：central 走阿里云镜像加速依赖下载
- 验证命令（在 backend/ 下）：`mvnw.cmd -v` → 应输出 Maven 3.8.8 + Java 17.0.20.1

## Node.js / npm / pnpm

实测时间 2026-10-29 17:25–17:30（版本、解析路径、镜像、安装连通性全部当场跑过）。

- 版本：`node` **v24.21.0** · `npm` **11.19.0** · `pnpm` **12.6.0**
- 位置：node/npm 装在 `F:\node`（Windows 官方 zip 版；`node_modules\npm` 与之配套，corepack 同目录）
- PATH 来源：**机器级 `Path` 里的 `F:\node\` 与 `F:\npm-global`**（不是用户级 Path），故全新终端直接可用、无需再配
- `where` 解析顺序（机器级 Path 在前，用户级 Path 在后）：
  - `node` → `F:\node\node.exe`（首命中；其后是 `F:\Anaconda\node.exe` = **v20.19.5**，别误用）
  - `npm` / `npx` → `F:\node\npm(.cmd)`、`F:\node\npx(.cmd)`
  - `pnpm` → `F:\npm-global\pnpm(.cmd)`（npm 全局安装，`npm ls -g` 里可见 `pnpm@12.6.0`）
- 镜像与缓存（用户级 `C:\Users\Administrator\.npmrc`，npm 与 pnpm **共用同一份**）：
  - `registry` = **https://registry.npmmirror.com/**（npmmirror 淘宝镜像；`npm config get registry` 与 `pnpm config get registry` 一致）
  - `cache` = `F:\Cache\npm` · `prefix`（npm 全局安装目录）= `F:\npm-global`
  - pnpm 独立内容寻址仓库（store）：`F:\.pnpm-store\v11`（`pnpm store path`）
- 连通性实测：`npm ping` → PONG（走 npmmirror）；`npm view vue version` → 3.5.44（可正常取包元数据）
- ⚠️ 沙箱/DSH 会话内的 shell 会在 PATH **最前**插入自己的 node（`C:\Users\Administrator\.dsh-win\node`，同为 v24.21.0）；写脚本做版本判据时用 `F:\node\node.exe` 全路径更稳
- ⚠️ **构建脚本默认被拦**（npm 11 与 pnpm 12 的 install-scripts 安全策略）：`esbuild` 这类带 postinstall 的包会报 `Ignored build scripts`。实测 vite@5 仍可正常跑（`@esbuild/win32-x64` 预编译二进制直接可用，`npx vite --version` → `vite/5.4.21 win32-x64 node-v24.21.0`），**不影响本项目**；若将来某个包确实需要跑 postinstall，用 `npm install-scripts approve <pkg>` / `pnpm approve-builds` 放行
- 包管理器选择：**npm 与 pnpm 两者都可用**（即便拦构建脚本也能跑通 vite）。工程骨架票（票 05）落地时二选一并把理由写进该票（前端锁文件只能留一个）

## Nginx 1.28.3（2026-11-10 安装）

V3 部署演示环境的前置（站点配置与启停脚本见 `deploy/`）。这是本机唯一一个 Web 服务器进程，演示时监听 80。

- 位置：`F:\dev-tools\nginx-1.28.3`（官方 [nginx.org](https://nginx.org/download/) Windows zip 稳定分支 1.28.3；安装包留档 `F:\dev-tools\downloads\nginx-1.28.3.zip`）
- 版本实测：`nginx.exe -v` → `nginx version: nginx/1.28.3`；`nginx.exe -t` → `syntax is ok` / `test is successful`
- 80 端口占用情况：安装前本机**无** 80 端口 LISTENING 进程（`netstat -ano -p TCP` 实测），因此站点直接监听 80，不需要改端口；安装后默认站点经 `http://127.0.0.1/` 实测返回 200 且 `Server: nginx/1.28.3`（验收完已停）
- ⚠️ Nginx 的 `conf/`、`logs/`、`temp/` 均按**当前工作目录**解析：命令须在 `F:\dev-tools\nginx-1.28.3` 下执行，否则报找不到配置文件
- 常用命令（cwd = Nginx 根目录）：
  - 启动：`Start-Process -FilePath '.\nginx.exe' -WorkingDirectory 'F:\dev-tools\nginx-1.28.3'`（或直接双击 `nginx.exe`）
  - 停止：`.\nginx.exe -s stop` · 重载：`.\nginx.exe -s reload` · 校验：`.\nginx.exe -t`
  - 带站点配置启动（本项目的正式用法）：见 [deploy/start-demo.ps1](../deploy/start-demo.ps1)
- 全局只有一个 Nginx 进程：同事先确认 80 未被占用，再启动；`stop-demo.ps1` 负责回收，不留残留

## 本地演示部署（V3，2026-11-10 落地）

演示形态：**一个 Nginx 进程（80）+ 一个后端 jar（8080）**，浏览器侧只有 `http://127.0.0.1/` 一个源。

- 一键起站：`.\deploy\start-demo.ps1`（先起后端 jar 并等 `/api/ping` 健康，再起 Nginx；前置缺失给中文报错且不进入半启动状态）
- 一键停站：`.\deploy\stop-demo.ps1`（回收 Nginx 与后端，确认 80 / 8080 均已释放）
- 断网验证：`F:\node\node.exe deploy\verify-demo.mjs`（**须先断网**；脚本自己校验外网不可达，在线时会拒绝下结论并退出码 2）。本机仅完成在线预演 19/19，断网取证按作者决定推迟到答辩电脑执行。
- 站点配置唯一事实源：[deploy/nginx/nginx.conf](../deploy/nginx/nginx.conf)（托管 `frontend/dist`，`/api` 与 `/uploads` 反代到 8080，history 路由回落 `index.html`）
- 产物位置：前端 `frontend/dist`（`pnpm build`）；后端 `backend/target/travel-share-backend-0.0.1-SNAPSHOT.jar`（`backend/` 下 `.\mvnw.cmd -DskipTests package`）
- 运行期目录：`F:\dev-tools\nginx-runtime`（`conf/` 站点配置副本、`web/` 前端产物镜像、`logs/`、`temp/`），**必须放在纯 ASCII 路径**下：
  Nginx 1.28 的 Windows 版走 ANSI 文件 API，无法打开含非 ASCII 字符的仓库路径（本仓库路径含「—」），因此启动脚本每次同步产物到该目录再托管。
- 后端工作目录固定为 `backend/`：上传目录 `app.upload-dir: ./uploads` 是**相对进程工作目录**的，`java -jar` 从 `backend/` 启动时落 `backend/uploads`，与 `mvnw spring-boot:run` 开发态完全一致；换目录启动会把图片写到别处。

### V3 实测数据（论文可引用）

| 项 | 实测值 |
| --- | --- |
| 后端 jar 体积 | 46,794,806 字节（44.63 MB） |
| 后端 jar 冷启动 | 5.61 秒（`java -jar` 到 `/api/ping` 返回 200，本机含 MySQL/Redis 连接初始化） |
| 单源入口 | `http://127.0.0.1/` 返回站点 `index.html`；`/api/ping`、`/api/home/*`、`/api/article/*` 均经 80 端口反代返回统一信封 |
| 上传链路 | 4.2 MB 图片经 80 端口上传 → `/uploads/**` 回读 200（证明 Nginx 未按默认 1 MB 提前截断，5 MB 上限由后端承担） |
| 缓存策略 | `/assets/*`：`Cache-Control: max-age=2592000`；`/index.html`：`Cache-Control: no-cache` |
| history 回落 | `/article/1`、`/admin/dashboard`、不存在路径均返回 `index.html`（HTTP 200），由前端路由接管（站内 404 视图） |
| Knife4j | `http://127.0.0.1:8080/doc.html` 直连后端 HTTP 200（生产形态下仍可用） |
| 浏览器实测 | Chrome 156.0.8078.80 经 80 端口：游客首页四区块/列表/详情、登录 → 个人中心、管理员看板与数据分析 ECharts 均正常，控制台零 CORS 报错 |

## Agent 运行环境（DSH 0.2.2-rc.1，2026-11-11 升级）

开发过程由 DeepSeek Harness（dsh）驱动。它不是项目运行时依赖，但决定了「谁在改代码、用哪些插件与 skills」，换机 / 回退 / 答辩机部署时都要靠这一节回答「我用的是哪个版本、怎么装回来的」。2026-11-11 由 `0.2.1-rc.2` 升级到 `0.2.2-rc.1`，对话、插件、skills、配置全部保留（数据目录本就不随版本走，实际只迁移了 profile 这一层）。

- 启动方式：**只能经启动器** `F:\dsh\PCL-Deepseek-Harness-Launcher.exe` 启动，不要绕过它直接敲 `dsh`（端口与 profile 由启动器决定）。启动器按 `--profile 0.2.2-rc.1 --port 10722 --no-open` 拉起，界面入口 `http://127.0.0.1:10722`
- CLI 本体：`C:\Users\Administrator\.dsh-win\versions\0.2.2-rc.1\dsh.cmd`；私有便携 Node `C:\Users\Administrator\.dsh-win\node\node.exe`（v24.21.0 —— 与 `F:\node` 的 v24.21.0 同号但**不是同一份**，见「Node.js / npm / pnpm」一节关于 PATH 插入的说明）
- 共享数据：`C:\Users\Administrator\.dsh\`（`sessions` / `attachments` / `storages` / `skills` / `plugins`），**跨版本共享，不随版本迁移**
- 每版本 profile：`C:\Users\Administrator\.dsh\profiles\<版本名>\`，**目录名必须等于版本名**；真正的手工配置在 `cordis.patch.yml`，`cordis.yml` 只是组合后的空根配置
- 插件版本豁免：`C:\Users\Administrator\.dsh\profiles\0.2.2-rc.1\compatibility.json`，共三条（这三家的 peer 范围尚未覆盖 0.2.2，上游发新版后应重新评估、能升就撤豁免）：
  - `@deepseek-ai/dsh-toolkit@0.0.1` → `0.2.1-rc.1` / `0.2.1-rc.2` / `0.2.2-rc.1`
  - `@anionex/dsh-vision-toolkit@0.1.49` → `0.2.2-rc.1`
  - `dsh-workbuddy-connect@0.7.6` → `0.2.1-rc.1`
- 回退：**旧版本 `0.2.1-rc.2` 已于 2026-11-11 删除**（`versions\0.2.1-rc.2` 694 MB + `profiles\0.2.1-rc.2` 1.6 GB，逻辑体积约 2.26 GB，实际回收 0.86 GB，原因见本节末「清理记录」）。因此**不再是「启动器切一下就回去」**，只剩重建式回退：启动器重装 `0.2.1-rc.2` → 用 `F:\dsh\DSHL\backup\dsh-0.2.1-rc.2-profile-recipe-20261111.zip`（9 个配置文件：package.json / pnpm-lock.yaml / pnpm-workspace.yaml / cordis.patch.yml / cordis.yml / compatibility.json / .npmrc / .super-code-presets.json / 一个 .bak）还原到 `profiles\0.2.1-rc.2\` → 在该目录 `pnpm install` 重装依赖。需要网络，耗时数分钟；`node_modules` 不在备份内
- 已知告警（**升级前就存在，不影响使用**）：启动时固定刷一行 `dsh-at-file (dsh-at-file): TypeError: ctx.settings.register is not a function`。根因是 dsh 的 `ctx.settings` 已改为 `SettingsForms`（只有 describe / read / write），而 `dsh-at-file@0.7.0` 仍在调旧的 `register`；唯一损失是该插件的设置项无法注册，`@ 文件引用` 其余功能正常。**保持现状**——修它要改 `node_modules` 里的第三方代码，下次 `pnpm add` 会被覆盖
- ⚠️ 注册表 `HKCU\Software\DSHL` 里 `HarnessSelectedVersion` 仍是旧值 `0.2.0-rc.2`，但启动器实际读的是 `HarnessSelectedEntry` / `HarnessSelectedVersionWin` / `HarnessLastProfile` / `PluginTargetProfile` 四个值，实测不影响启动。**将来若启动异常，这是第一个要复核的值**（其余 DPAPI 加密值一律不要动）
- 排障入口：启动器日志 `F:\dsh\DSHL\Log1.txt`（最有用——启动命令、版本库、插件告警都在这里）；`C:\Users\Administrator\.dsh\logs\startup-*.log` 是 dsh 自己的分阶段日志，但最近一份（11-11 10:20）记录的是升级调试期那次**失败**启动（`4 required plugins did not activate`），不是当前实例，别拿它当下现状

复核命令（任何时候想确认「我现在跑的是哪个 dsh」，输出里应含 `0.2.2-rc.1`）：

```powershell
Get-CimInstance Win32_Process -Filter "Name='node.exe'" |
  Where-Object { $_.CommandLine -match 'dsh-win' } |
  ForEach-Object { $_.CommandLine }
```

升级流程要点（下次升级直接照做）：

1. 查 npm dist-tags 的 `latest` 确认目标版本，并确认 `~/.dsh-win/versions/<目标版本>/dsh.cmd --version` 正确（没有就先让启动器装）
2. `robocopy` 旧 profile 到 `profiles/<目标版本>`（`/E /MT:16`），再把 `package.json` 的 `name` 改掉
3. **先在新版本上用临时端口真实启动一次**（`--no-open`），别急着改注册表
4. 按启动日志逐个修：`skipping profile bundle` = peer 不兼容 → 有新版就 `pnpm add`，没新版写 `compatibility.json` 豁免；`required plugin failed` → 看堆栈里的插件来源路径，多半是它用了新 dsh 已移除的服务。`dsh-ops` 这类**注入型**插件挂掉时，报错会伪装成十几个其他插件失败，看第一个堆栈比看失败数量有用
5. 反复启动，直到 0 条 skip / 0 个 failed
6. 最后才改注册表那四个值，并提醒用户重启实例

### 本次升级的清理记录（2026-11-11）

- **已删除**：`C:\Users\Administrator\.dsh-win\versions\0.2.1-rc.2\`（694 MB）与 `C:\Users\Administrator\.dsh\profiles\0.2.1-rc.2\`（1.6 GB，逻辑体积合计约 2.26 GB）。**实际回收只有 0.86 GB**：`C:\` 可用空间 10.57 GB → 11.43 GB。差额原因是 pnpm 用硬链接从内容寻址仓库（`C:\Users\Administrator\AppData\Local\pnpm\store`，2.75 GB）供货——删掉 profile 里的链接并不释放 store 里那份内容。想进一步回收，只能对 store 做 `pnpm store prune`（会清掉无人引用的包，下次装依赖需重新下载），本次**未执行**
- **备份位置**：`F:\dsh\DSHL\backup\` —— `dsh-0.2.1-rc.2-profile-recipe-20261111.zip`（89 KB，旧 profile 的九个配置文件）与 `registry-20261111.json`（改动前的注册表两个版本表原字符串，含还原说明）
- **注册表**：`DshEntryMeta` 与 `HarnessEntryPorts` 中的 `win:ver:0.2.1-rc.2` 条目已同步删除，避免启动器列出「点了也起不来」的僵尸版本；其余键逐一保留
- `profiles\web`、`profiles\headless`、`profiles\.dshl-trash` **不在本次删除范围**（它们不是旧版本的副本）

## 磁盘与安装包

- 全部装在 `F:\dev-tools`（downloads/ 安装包已清理；scripts/ 保留安装与还原脚本）
- Node 工具链的缓存与全局目录不在 `F:\dev-tools`：npm 缓存在 `F:\Cache\npm`、全局包在 `F:\npm-global`、pnpm store 在 `F:\.pnpm-store`
