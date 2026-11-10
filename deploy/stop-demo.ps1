# Travel Share · 一键停站：回收 Nginx 与后端 jar，结束不留 80 / 8080 端口占用
#
# 用法：.\deploy\stop-demo.ps1 [-HttpPort 80] [-BackendPort 8080]
# 幂等：没有任何在跑的进程时只提示一句并正常返回（退出码 0）。

param(
    [int]$HttpPort = 80,
    [int]$BackendPort = 8080,
    [string]$NginxHome = $(if ($env:NGINX_HOME) { $env:NGINX_HOME } else { 'F:\dev-tools\nginx-1.28.3' }),
    [string]$RuntimeDir = 'F:\dev-tools\nginx-runtime'
)

$ErrorActionPreference = 'Stop'
$JarName = 'travel-share-backend-0.0.1-SNAPSHOT.jar'
$ConfPath = Join-Path $RuntimeDir 'conf\nginx.conf'

function Get-Listener([int]$port) {
    Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
}

Write-Host '== 停止 Travel Share 本地演示环境 ==' -ForegroundColor Cyan

# ---------- 1 停 Nginx ----------
$nginxProcs = Get-CimInstance Win32_Process -Filter "Name = 'nginx.exe'" -ErrorAction SilentlyContinue |
    Where-Object { $_.CommandLine -like "*$RuntimeDir*" }
if ($nginxProcs) {
    $nginxExe = Join-Path $NginxHome 'nginx.exe'
    if (Test-Path $nginxExe -PathType Leaf) {
        & $nginxExe -p $RuntimeDir -c $ConfPath -s quit 2>$null | Out-Null
    }
    Start-Sleep -Seconds 2
    $left = Get-CimInstance Win32_Process -Filter "Name = 'nginx.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like "*$RuntimeDir*" }
    if ($left) {
        $left | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    }
    Write-Host '[1/2] Nginx 已停止'
} else {
    Write-Host '[1/2] Nginx 未在运行（无需处理）'
}

# ---------- 2 停后端 jar ----------
$backendProcs = Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" -ErrorAction SilentlyContinue |
    Where-Object { $_.CommandLine -like "*$JarName*" }
if ($backendProcs) {
    $backendProcs | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Write-Host '[2/2] 后端 jar 已停止'
} else {
    Write-Host '[2/2] 后端 jar 未在运行（无需处理）'
}

# ---------- 3 端口回收确认 ----------
$deadline = (Get-Date).AddSeconds(10)
while ((Get-Date) -lt $deadline) {
    if (-not (Get-Listener $HttpPort) -and -not (Get-Listener $BackendPort)) { break }
    Start-Sleep -Milliseconds 500
}
$httpLeft = Get-Listener $HttpPort
$backendLeft = Get-Listener $BackendPort
if ($httpLeft -or $backendLeft) {
    Write-Host "[警告] 仍有端口占用：$HttpPort=$([bool]$httpLeft) $BackendPort=$([bool]$backendLeft)。可能不是本脚本启动的进程，请人工确认。" -ForegroundColor Yellow
} else {
    Write-Host "端口 $HttpPort 与 $BackendPort 均已释放。" -ForegroundColor Green
}
