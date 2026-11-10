# Travel Share · 一键起站（本地演示形态：Nginx 80 + Spring Boot jar 8080）
#
# 前置条件（缺一不可，脚本会逐项检查并给出中文报错）：
#   1. 已安装 Nginx（默认 F:\dev-tools\nginx-1.28.3，可用 -NginxHome 或环境变量 NGINX_HOME 覆盖）；
#   2. 已构建后端可执行 jar：backend/ 下 `.\mvnw.cmd -DskipTests package`；
#   3. 已构建前端产物：frontend/ 下 `pnpm build`（产物 frontend/dist）；
#   4. 80 与 8080 端口空闲（或正好是本脚本上次启动的进程）。
#
# 用法：
#   .\deploy\start-demo.ps1                # 默认 80 + 8080
#   .\deploy\start-demo.ps1 -HttpPort 8081 -BackendPort 8082
#   .\deploy\stop-demo.ps1                 # 一键停站
#
# 说明：本脚本不含任何凭据；数据库 / Redis 连接沿用 backend/src/main/resources/application.yml。
# 幂等：重复执行时若检测到本脚本启动的进程仍在运行，只提示「已在运行」并返回，不会起第二份。

param(
    [int]$HttpPort = 80,
    [int]$BackendPort = 8080,
    [string]$NginxHome = $(if ($env:NGINX_HOME) { $env:NGINX_HOME } else { 'F:\dev-tools\nginx-1.28.3' }),
    [string]$RuntimeDir = 'F:\dev-tools\nginx-runtime',
    [string]$JavaExe = $(if ($env:JAVA_EXE) { $env:JAVA_EXE } else { 'F:\dev-tools\jdk17\bin\java.exe' })
)

$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $PSScriptRoot
$JarName = 'travel-share-backend-0.0.1-SNAPSHOT.jar'
$JarPath = Join-Path $RepoRoot "backend\target\$JarName"
$DistDir = Join-Path $RepoRoot 'frontend\dist'
$ConfPath = Join-Path $RuntimeDir 'conf\nginx.conf'

function Fail([string]$message) {
    Write-Host "[失败] $message" -ForegroundColor Red
    exit 1
}

function Get-Listener([int]$port) {
    Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
}

function Get-DemoBackendProcess {
    Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like "*$JarName*" } |
        Select-Object -First 1
}

function Get-DemoNginxProcess {
    Get-CimInstance Win32_Process -Filter "Name = 'nginx.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like "*$RuntimeDir*" } |
        Select-Object -First 1
}

Write-Host '== Travel Share 本地演示环境 ==' -ForegroundColor Cyan

# ---------- 1 前置检查 ----------
if (-not (Test-Path (Join-Path $NginxHome 'nginx.exe') -PathType Leaf)) {
    Fail "未找到 Nginx 可执行文件：$NginxHome\nginx.exe。请按 docs/DEV-ENVIRONMENT.md 安装 Nginx，或用 -NginxHome 指定路径。"
}
if (-not (Test-Path $JarPath -PathType Leaf)) {
    Fail "未找到后端 jar：$JarPath。请先在 backend/ 下执行 .\mvnw.cmd -DskipTests package。"
}
if (-not (Test-Path $DistDir -PathType Container)) {
    Fail "未找到前端构建产物：$DistDir。请先在 frontend/ 下执行 pnpm build。"
}
if (-not (Test-Path $JavaExe -PathType Leaf)) {
    Fail "未找到 Java 可执行文件：$JavaExe。请用 -JavaExe 指定 JDK 17 的 java.exe。"
}

# ---------- 2 幂等：已在运行则直接返回 ----------
$backendProc = Get-DemoBackendProcess
$nginxProc = Get-DemoNginxProcess
$httpListener = Get-Listener $HttpPort
$backendListener = Get-Listener $BackendPort
if ($backendProc -and $nginxProc -and $httpListener -and $backendListener) {
    Write-Host "[已在运行] 演示环境已在运行：http://127.0.0.1/（后端 127.0.0.1:$BackendPort）" -ForegroundColor Yellow
    Write-Host "如需重启：先执行 .\deploy\stop-demo.ps1，再执行本脚本。"
    exit 0
}

if ($httpListener) {
    $owner = (Get-CimInstance Win32_Process -Filter "ProcessId = $($httpListener.OwningProcess)" -ErrorAction SilentlyContinue).CommandLine
    if ($owner -like "*$RuntimeDir*") {
        Fail "检测到上次残留的 Nginx（PID $($httpListener.OwningProcess)）。请先执行 .\deploy\stop-demo.ps1 再起站。"
    }
    Fail "端口 $HttpPort 已被其他进程占用（PID $($httpListener.OwningProcess)，$owner）。请先释放端口或改用 -HttpPort。"
}
if ($backendListener) {
    $owner = (Get-CimInstance Win32_Process -Filter "ProcessId = $($backendListener.OwningProcess)" -ErrorAction SilentlyContinue).CommandLine
    if ($owner -like "*$JarName*") {
        Fail "检测到上次残留的后端 jar（PID $($backendListener.OwningProcess)）。请先执行 .\deploy\stop-demo.ps1 再起站。"
    }
    Fail "端口 $BackendPort 已被其他进程占用（PID $($backendListener.OwningProcess)，$owner）。请先释放端口或改用 -BackendPort。"
}

# ---------- 3 同步运行期产物（Nginx 无法读取含非 ASCII 的仓库路径）----------
Write-Host "[1/5] 同步站点配置与前端产物到运行期目录：$RuntimeDir"
New-Item -ItemType Directory -Force -Path (Join-Path $RuntimeDir 'conf') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $RuntimeDir 'logs') | Out-Null
foreach ($d in 'client_body', 'proxy', 'fastcgi', 'uwsgi', 'scgi') {
    New-Item -ItemType Directory -Force -Path (Join-Path $RuntimeDir "temp\$d") | Out-Null
}
Copy-Item (Join-Path $RepoRoot 'deploy\nginx\nginx.conf') $ConfPath -Force

# 站点配置里的端口与本脚本参数保持一致（HTTP 端口 / 后端端口都只在这里落一次）
$conf = Get-Content $ConfPath -Raw
$conf = $conf -replace 'listen\s+80;', "listen $HttpPort;"
$conf = $conf -replace 'server\s+127\.0\.0\.1:8080;', "server 127.0.0.1:$BackendPort;"
Set-Content $ConfPath $conf -Encoding utf8NoBOM

$WebDir = Join-Path $RuntimeDir 'web'
if (Test-Path $WebDir) { Remove-Item $WebDir -Recurse -Force }
Copy-Item $DistDir $WebDir -Recurse -Force

# ---------- 4 启动后端并等健康 ----------
Write-Host "[2/5] 启动后端 jar：$JarName"
$backend = Start-Process -FilePath $JavaExe `
    -ArgumentList @('-jar', "target\$JarName") `
    -WorkingDirectory (Join-Path $RepoRoot 'backend') `
    -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput (Join-Path $RuntimeDir 'logs\backend.out.log') `
    -RedirectStandardError (Join-Path $RuntimeDir 'logs\backend.err.log')

Write-Host "[3/5] 等待后端健康：http://127.0.0.1:$BackendPort/api/ping"
$deadline = (Get-Date).AddSeconds(90)
$healthy = $false
while ((Get-Date) -lt $deadline) {
    if ($backend.HasExited) { break }
    try {
        $ping = Invoke-WebRequest "http://127.0.0.1:$BackendPort/api/ping" -UseBasicParsing -TimeoutSec 3
        if ($ping.StatusCode -eq 200) { $healthy = $true; break }
    } catch { }
    Start-Sleep -Milliseconds 500
}
if (-not $healthy) {
    if ($backend.HasExited) { Fail "后端进程已退出，启动失败。请查看日志：$RuntimeDir\logs\backend.err.log" }
    Stop-Process -Id $backend.Id -Force -ErrorAction SilentlyContinue
    Fail "后端在 90 秒内未就绪，已回收进程。请查看日志：$RuntimeDir\logs\backend.out.log"
}
Write-Host "      后端就绪（PID $($backend.Id)）" -ForegroundColor Green

# ---------- 5 启动 Nginx 并等站点就绪 ----------
Write-Host "[4/5] 启动 Nginx（$NginxHome）"
$nginx = Start-Process -FilePath (Join-Path $NginxHome 'nginx.exe') `
    -ArgumentList @('-p', $RuntimeDir, '-c', $ConfPath) `
    -WorkingDirectory $NginxHome `
    -WindowStyle Hidden -PassThru

Write-Host "[5/5] 等待站点健康：http://127.0.0.1:$HttpPort/"
$deadline = (Get-Date).AddSeconds(30)
$siteUp = $false
while ((Get-Date) -lt $deadline) {
    try {
        $site = Invoke-WebRequest "http://127.0.0.1:$HttpPort/" -UseBasicParsing -TimeoutSec 3
        if ($site.StatusCode -eq 200) { $siteUp = $true; break }
    } catch { }
    Start-Sleep -Milliseconds 500
}
if (-not $siteUp) {
    # 启动失败路径：先回收后端，再尝试停掉 Nginx，绝不留半启动状态
    & (Join-Path $NginxHome 'nginx.exe') -p $RuntimeDir -c $ConfPath -s stop 2>$null | Out-Null
    Stop-Process -Id $backend.Id -Force -ErrorAction SilentlyContinue
    Fail "Nginx 在 30 秒内未就绪，已回收后端与 Nginx。请查看日志：$RuntimeDir\logs\error.log"
}

Write-Host ''
Write-Host "演示环境已就绪：http://127.0.0.1/" -ForegroundColor Green
Write-Host "  前端静态产物：$DistDir"
Write-Host "  后端 jar：$JarPath（直连调试 http://127.0.0.1:$BackendPort/api/ping）"
Write-Host "  Nginx 运行期目录：$RuntimeDir"
Write-Host '  一键停站：.\deploy\stop-demo.ps1'
