/**
 * V3 · 本地部署与断网验证（可重放，零第三方依赖，Node 原生能力）。
 *
 * 这张脚本回答一件事：断开外网后，只靠本机 Nginx(80) + Spring Boot jar(8080) + 本地 MySQL/Redis，
 * 三角色主叙事是否仍能完整演示。输出按「每条核对一行结论 + 关键实测值」组织，可直接贴进论文。
 *
 * 前置条件：
 *   1. 已完成 `pnpm build`（frontend/dist）与 `.\mvnw.cmd -DskipTests package`（backend/target/*.jar）；
 *   2. 已安装 Nginx（默认 F:\dev-tools\nginx-1.28.3，可用 NGINX_HOME 覆盖）；
 *   3. 本地 MySQL（3307）与 Redis（6379）在跑；开发库处于种子集口径（user 7 / article 17 全表 = 16 未删）；
 *   4. 80 与 8080 空闲。
 *
 * 断网方式（必须先断网再运行本脚本，脚本自己会校验而不假设）：
 *   推荐「禁用物理网卡」或「移除默认路由」——这两种方式让整台机器失去外网出口，
 *   才能证明系统没有任何外网依赖。改 hosts / 改 DNS 只影响域名解析，直连 IP 的外呼仍然成立，
 *   不足以证明「断网可演示」，因此本脚本采用「能否 TCP 连通外网 IP」作为断网成立的判据：
 *   只要能连上 223.5.5.5 / 8.8.8.8 / www.baidu.com 中的任意一个，就判「断网未成立」并退出（退出码 2）。
 *
 * 用法：
 *   断网后执行：node deploy/verify-demo.mjs
 *   可选环境变量：DEMO_BASE（默认 http://127.0.0.1）、NGINX_HOME、MYSQL_EXE（默认 F:\dev-tools\mysql-8.0\bin\mysql.exe）
 *
 * 数据口径：脚本自建探针账号 + 探针攻略，结束时物理清理由它产生的全部数据（用户 / 攻略 / 互动 / 上传文件），
 * 并在前后各核对一次种子集口径，保证论文证据里不残留探针。
 */

import { spawnSync } from 'node:child_process'
import { readFileSync, unlinkSync, existsSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import dns from 'node:dns/promises'
import net from 'node:net'

const HERE = dirname(fileURLToPath(import.meta.url))
const REPO = dirname(HERE)
const BASE = process.env.DEMO_BASE ?? 'http://127.0.0.1'
const MYSQL_EXE = process.env.MYSQL_EXE ?? 'F:\\dev-tools\\mysql-8.0\\bin\\mysql.exe'

const SEED_USERS = 7
const SEED_ARTICLES_ALL = 17
const SEED_ARTICLES_VISIBLE = 16

const PROBE_USERNAME = 'pv' + Date.now().toString(36)
const PROBE_PASSWORD = 'probe123'
/** 种子注释（backend/src/main/resources/db/seed.sql）写明 admin 口令为 admin123，属演示账号；可用环境变量覆盖。 */
const ADMIN = {
  username: process.env.DEMO_ADMIN_USER ?? 'admin',
  password: process.env.DEMO_ADMIN_PASSWORD ?? 'admin123',
}
/** 在线预演开关（DEMO_ALLOW_ONLINE=1）：只用于断网前排障，输出不得作为断网证据。 */
const ONLINE_DRY_RUN = process.env.DEMO_ALLOW_ONLINE === '1'

const state = { probeUserId: null, articleId: null, uploads: [], siteStarted: false }
const results = []

function record(ok, name, detail) {
  results.push({ ok, name, detail })
  console.log(`${ok ? '[通过]' : '[失败]'} ${name} | ${detail}`)
}

async function step(name, fn) {
  try {
    const detail = await fn()
    record(true, name, detail)
    return detail
  } catch (e) {
    record(false, name, e.message)
    return null
  }
}

// ---------------------------------------------------------------- HTTP

async function api(path, options = {}) {
  const headers = { ...(options.token ? { Authorization: `Bearer ${options.token}` } : {}) }
  let body
  if (options.json !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(options.json)
  } else if (options.form !== undefined) {
    body = options.form
  }
  const res = await fetch(BASE + path, { method: options.method ?? 'GET', headers, body })
  const text = await res.text()
  let json = null
  try {
    json = JSON.parse(text)
  } catch {
    // 非 JSON（静态资源 / HTML）按原文返回
  }
  return { status: res.status, text, json }
}

function requireOk(res, what) {
  if (res.status !== 200 || (res.json && res.json.code !== 200)) {
    throw new Error(`${what} 失败：HTTP ${res.status}，响应 ${res.text.slice(0, 120)}`)
  }
  return res.json.data
}

// ---------------------------------------------------------------- 数据库守卫 / 清理

function dbConfig() {
  const yml = readFileSync(join(REPO, 'backend', 'src', 'main', 'resources', 'application.yml'), 'utf8')
  const url = yml.match(/url:\s*jdbc:mysql:\/\/127\.0\.0\.1:(\d+)\/([^?\s]+)/)
  const user = yml.match(/username:\s*([^\s]+)/)
  const password = yml.match(/password:\s*"([^"]*)"/)
  if (!url || !user || !password) throw new Error('无法从 application.yml 读取数据库连接配置')
  return { port: url[1], name: url[2], user: user[1], password: password[1] }
}

function mysql(sql, db) {
  if (!existsSync(MYSQL_EXE)) throw new Error(`未找到 mysql 客户端：${MYSQL_EXE}（可用 MYSQL_EXE 覆盖）`)
  const res = spawnSync(
    MYSQL_EXE,
    ['-h127.0.0.1', `-P${db.port}`, `-u${db.user}`, `-D${db.name}`, '-N', '-B', '-e', sql],
    { env: { ...process.env, MYSQL_PWD: db.password }, encoding: 'utf8' },
  )
  if (res.status !== 0) throw new Error(`mysql 执行失败：${(res.stderr || '').trim().slice(0, 200)}`)
  return res.stdout.trim()
}

function seedCounts(db) {
  const row = mysql(
    'SELECT (SELECT COUNT(*) FROM user), (SELECT COUNT(*) FROM article), (SELECT COUNT(*) FROM article WHERE deleted = 0)',
    db,
  )
  const [users, all, visible] = row.split('\t').map(Number)
  return { users, all, visible }
}

function cleanupProbe(db) {
  const uid = state.probeUserId
  const aid = state.articleId
  if (uid !== null || aid !== null) {
    const cond = [uid !== null ? `user_id = ${uid}` : null, aid !== null ? `article_id = ${aid}` : null]
      .filter(Boolean)
      .join(' OR ')
    if (cond) {
      mysql(`DELETE FROM comment WHERE ${cond}; DELETE FROM like_record WHERE ${cond}; DELETE FROM collect_record WHERE ${cond};`, db)
    }
  }
  if (aid !== null) {
    mysql(`DELETE FROM article_tag WHERE article_id = ${aid}; DELETE FROM article WHERE id = ${aid};`, db)
  }
  if (state.probeUserId !== null) {
    mysql(`DELETE FROM user WHERE id = ${state.probeUserId};`, db)
  }
  for (const url of state.uploads) {
    const file = join(REPO, 'backend', 'uploads', url.replace(/^\/uploads\//, ''))
    if (existsSync(file)) unlinkSync(file)
  }
}

// ---------------------------------------------------------------- 断网校验

function tcpReachable(host, port, timeoutMs = 3000) {
  return new Promise((resolve) => {
    const socket = net.connect({ host, port })
    const done = (ok) => {
      socket.destroy()
      resolve(ok)
    }
    socket.setTimeout(timeoutMs)
    socket.once('connect', () => done(true))
    socket.once('timeout', () => done(false))
    socket.once('error', () => done(false))
  })
}

async function assertOffline() {
  if (ONLINE_DRY_RUN) {
    return '在线预演模式（DEMO_ALLOW_ONLINE=1）：断网校验被跳过，本次输出不得作为断网证据'
  }
  const probeTargets = [
    ['223.5.5.5', 53],
    ['8.8.8.8', 53],
    ['www.baidu.com', 443],
  ]
  const reachable = []
  for (const [host, port] of probeTargets) {
    if (await tcpReachable(host, port)) reachable.push(`${host}:${port}`)
  }
  let dnsOk = false
  try {
    await dns.lookup('www.baidu.com')
    dnsOk = true
  } catch {
    dnsOk = false
  }
  if (reachable.length > 0) {
    throw new Error(`断网未成立：仍可连通 ${reachable.join('、')}。请先禁用物理网卡或移除默认路由，再重跑本脚本。`)
  }
  return `外网 TCP 不可达（探测 ${probeTargets.map(([h, p]) => `${h}:${p}`).join(' / ')} 全部失败）；域名解析 ${dnsOk ? '仍可用（缓存）' : '亦失败'}`
}

// ---------------------------------------------------------------- 主流程

function runPowerShell(script) {
  const res = spawnSync(
    'pwsh',
    ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', join(HERE, script)],
    { cwd: REPO, stdio: 'inherit' },
  )
  if (res.error) {
    console.error(`无法调用 PowerShell 7（pwsh）：${res.error.message}`)
    return 1
  }
  return res.status
}

async function main() {
  console.log('============================================================')
  console.log('V3 部署与断网验证 · ' + new Date().toLocaleString('zh-CN'))
  console.log('单源入口：' + BASE + '（Nginx 80）')
  if (ONLINE_DRY_RUN) console.log('⚠ 在线预演模式：本输出仅用于排障，不得作为 NFR-06 断网证据')
  console.log('============================================================')

  const db = dbConfig()

  // 0. 断网必须在任何结论之前成立
  const offline = await step('断网成立校验（外网不可达）', assertOffline)
  if (!offline) {
    console.log('结论：断网未成立，未产生任何演示结论。')
    process.exit(2)
  }

  // 0.1 种子集口径守卫
  const before = seedCounts(db)
  if (before.users !== SEED_USERS || before.all !== SEED_ARTICLES_ALL || before.visible !== SEED_ARTICLES_VISIBLE) {
    console.log(
      `[失败] 种子集口径守卫 | 期望 user ${SEED_USERS} / article ${SEED_ARTICLES_ALL}（未删 ${SEED_ARTICLES_VISIBLE}），` +
        `实测 user ${before.users} / article ${before.all}（未删 ${before.visible}）。请先清理上次残留再重跑。`,
    )
    process.exit(3)
  }
  record(true, '种子集口径守卫（实测前）', `user ${before.users} / article ${before.all}（未删 ${before.visible}）`)

  // 1. 起站：后端 jar → Nginx
  const startStatus = runPowerShell('start-demo.ps1')
  if (startStatus !== 0) throw new Error('起站失败，见上方脚本输出')
  state.siteStarted = true

  // 2. 在线态：单进程起站 + 三条前缀都通
  await step('站点壳经 80 端口可取', async () => {
    const res = await api('/')
    if (res.status !== 200 || !res.text.includes('id="app"')) throw new Error(`HTTP ${res.status}`)
    return `HTTP 200，index.html 含 #app（${res.text.length} 字节）`
  })
  await step('/api 前缀经 80 端口反代可达', async () => {
    const data = requireOk(await api('/api/home/carousel'), '/api/home/carousel')
    return `/api/home/carousel HTTP 200，轮播 ${data.length} 条`
  })
  await step('history 路由刷新回落 index.html', async () => {
    const paths = ['/article/1', '/admin/dashboard', '/nope-xyz']
    for (const path of paths) {
      const res = await api(path)
      if (res.status !== 200 || !res.text.includes('id="app"')) throw new Error(`${path} 返回 HTTP ${res.status}`)
    }
    return `${paths.join(' / ')} 均返回 index.html（HTTP 200，站内 404 由前端路由兜底）`
  })
  await step('首页四区块均有数据（本地库 + 本地 Redis）', async () => {
    const [carousel, hot, latest, dest] = await Promise.all([
      api('/api/home/carousel').then((r) => requireOk(r, 'carousel')),
      api('/api/home/article/hot').then((r) => requireOk(r, 'hot')),
      api('/api/home/article/latest').then((r) => requireOk(r, 'latest')),
      api('/api/home/destination/hot').then((r) => requireOk(r, 'destination')),
    ])
    if (carousel.length === 0 || hot.length === 0 || latest.length === 0 || dest.length === 0) {
      throw new Error('存在空区块')
    }
    return `轮播 ${carousel.length} / 热门攻略 ${hot.length} / 最新发布 ${latest.length} / 热门目的地 ${dest.length}`
  })
  await step('游客浏览列表与详情', async () => {
    const page = requireOk(await api('/api/article/page?pageNum=1&pageSize=10'), '列表')
    const detail = requireOk(await api(`/api/article/${page.records[0].id}`), '详情')
    return `列表 ${page.total} 篇，首条详情「${detail.title}」HTTP 200`
  })

  // 3. 注册 → 登录 → 发布提交
  await step('注册新用户', async () => {
    const data = requireOk(
      await api('/api/auth/register', { method: 'POST', json: { username: PROBE_USERNAME, password: PROBE_PASSWORD } }),
      '注册',
    )
    state.probeUserId = data.id
    return `用户 ${data.username}（id ${data.id}）`
  })
  let userToken = null
  await step('登录并访问需鉴权接口（JWT 不依赖外部服务）', async () => {
    const login = requireOk(
      await api('/api/auth/login', { method: 'POST', json: { username: PROBE_USERNAME, password: PROBE_PASSWORD } }),
      '登录',
    )
    userToken = login.token
    requireOk(await api('/api/user/profile', { token: userToken }), '个人信息')
    return `token ${login.token.length} 字符，/api/user/profile HTTP 200`
  })
  await step('上传封面图（本地磁盘落地）', async () => {
    const png = readFileSync(join(REPO, 'docs', 'screenshots', 'guest-home-01.png'))
    const form = new FormData()
    form.append('file', new Blob([png], { type: 'image/png' }), 'probe.png')
    const data = requireOk(await api('/api/file/upload', { method: 'POST', token: userToken, form }), '上传')
    state.uploads.push(data.url)
    const read = await fetch(BASE + data.url)
    if (read.status !== 200) throw new Error(`回读 ${data.url} HTTP ${read.status}`)
    const back = Buffer.from(await read.arrayBuffer())
    if (!back.equals(png)) throw new Error('回读内容与原图不一致')
    return `${data.url} 上传后经 80 端口回读 HTTP 200 且字节逐一致（${png.length} 字节）`
  })
  await step('发布提交（进入待审）', async () => {
    const tags = requireOk(await api('/api/tag/list'), '标签')
    const payload = {
      title: `断网验证探针 ${PROBE_USERNAME}`,
      destinationId: 1,
      tagIds: [tags[0].id],
      coverImg: state.uploads[0],
      content: '<p>断网验证探针正文，脚本结束后物理删除。</p>',
      days: 2,
      cost: 300,
      action: 'submit',
    }
    const data = requireOk(await api('/api/article', { method: 'POST', token: userToken, json: payload }), '发布')
    state.articleId = data.id
    if (data.status !== 1) throw new Error(`期望待审(1)，实际 ${data.status}`)
    return `攻略 id ${data.id}，状态 1（待审）`
  })

  // 4. 管理员驳回 → 作者重投 → 管理员通过 → 前台可见
  let adminToken = null
  await step('管理员登录并驳回（理由留痕）', async () => {
    const login = requireOk(await api('/api/auth/login', { method: 'POST', json: ADMIN }), '管理员登录')
    adminToken = login.token
    const pending = requireOk(await api('/api/admin/article/page?pageNum=1&pageSize=50&status=1', { token: adminToken }), '待审列表')
    if (!pending.records.some((r) => r.id === state.articleId)) throw new Error('待审列表未出现探针攻略')
    requireOk(
      await api('/api/admin/article/audit', {
        method: 'PUT',
        token: adminToken,
        json: { id: state.articleId, action: 'reject', reason: '断网验证探针驳回', expectedStatus: 1 },
      }),
      '驳回',
    )
    return `id ${state.articleId}：待审列表可见 → reject 成功，理由「断网验证探针驳回」`
  })
  await step('作者重投（驳回 → 待审）', async () => {
    const data = requireOk(
      await api(`/api/article/${state.articleId}`, {
        method: 'PUT',
        token: userToken,
        json: { action: 'submit', expectedStatus: 3 },
      }),
      '重投',
    )
    if (data.status !== 1) throw new Error(`期望待审(1)，实际 ${data.status}`)
    return `状态 3（驳回）→ 1（待审）`
  })
  await step('管理员审核通过', async () => {
    requireOk(
      await api('/api/admin/article/audit', {
        method: 'PUT',
        token: adminToken,
        json: { id: state.articleId, action: 'approve', expectedStatus: 1 },
      }),
      '审核通过',
    )
    return `id ${state.articleId}：approve 成功（1 → 2）`
  })
  await step('通过后前台立即可见', async () => {
    const detail = requireOk(await api(`/api/article/${state.articleId}`), '前台详情')
    if (detail.status !== 2) throw new Error(`期望状态 2，实际 ${detail.status}`)
    return `游客视角 HTTP 200，状态 2（通过）`
  })

  // 5. 互动 → 个人中心
  await step('互动：点赞 / 收藏 / 评论', async () => {
    requireOk(await api(`/api/like/${state.articleId}`, { method: 'POST', token: userToken }), '点赞')
    requireOk(await api(`/api/collect/${state.articleId}`, { method: 'POST', token: userToken }), '收藏')
    requireOk(
      await api('/api/comment', { method: 'POST', token: userToken, json: { articleId: state.articleId, content: '断网验证评论' } }),
      '评论',
    )
    const detail = requireOk(await api(`/api/article/${state.articleId}`, { token: userToken }), '详情计数')
    return `点赞 ${detail.likeCount} / 收藏 ${detail.collectCount} / 评论 ${detail.commentCount}`
  })
  await step('个人中心三处可见', async () => {
    const profile = requireOk(await api('/api/user/profile', { token: userToken }), '个人信息')
    const mine = requireOk(await api('/api/user/article/page?pageNum=1&pageSize=10&status=2', { token: userToken }), '我的发布')
    if (!mine.records.some((r) => r.id === state.articleId)) throw new Error('我的发布未出现探针攻略')
    return `昵称「${profile.nickname}」；我的发布 ${mine.total} 篇含 id ${state.articleId}`
  })

  // 6. 后台治理：下架 → 前台不可见 → 恢复
  await step('后台治理：下架后前台 404、恢复后可见', async () => {
    requireOk(
      await api('/api/admin/article/audit', {
        method: 'PUT',
        token: adminToken,
        json: { id: state.articleId, action: 'off', reason: '断网验证探针下架', expectedStatus: 2 },
      }),
      '下架',
    )
    const off = await api(`/api/article/${state.articleId}`)
    if (off.status !== 404) throw new Error(`下架后期望 404，实际 ${off.status}`)
    requireOk(
      await api('/api/admin/article/audit', {
        method: 'PUT',
        token: adminToken,
        json: { id: state.articleId, action: 'restore', expectedStatus: 4 },
      }),
      '恢复',
    )
    const back = await api(`/api/article/${state.articleId}`)
    if (back.status !== 200) throw new Error(`恢复后期望 200，实际 ${back.status}`)
    return '下架 → 404；恢复 → 200'
  })
}

// ---------------------------------------------------------------- 入口（finally 语义）

let db = null
try {
  db = dbConfig()
  await main()
} catch (e) {
  record(false, '主流程中断', e.message)
} finally {
  try {
    if (db) cleanupProbe(db)
  } catch (e) {
    record(false, '探针数据清理', e.message)
  }
  if (state.siteStarted) {
    console.log('---- 回收进程（无论成功失败）----')
    runPowerShell('stop-demo.ps1')
  }
  if (db) {
    const after = seedCounts(db)
    const ok = after.users === SEED_USERS && after.all === SEED_ARTICLES_ALL && after.visible === SEED_ARTICLES_VISIBLE
    record(ok, '种子集口径守卫（实测后）', `user ${after.users} / article ${after.all}（未删 ${after.visible}）`)
  }

  const passed = results.filter((r) => r.ok).length
  const failed = results.length - passed
  console.log('============================================================')
  console.log(`汇总：通过 ${passed} 项 / 失败 ${failed} 项`)
  if (ONLINE_DRY_RUN) {
    console.log('结论：在线预演结束（不作为断网证据）。正式取证请断网后不带 DEMO_ALLOW_ONLINE 重跑。')
  } else {
    console.log(
      failed === 0
        ? '结论：断网状态下全流程可演示（NFR-06 断网判据成立）。'
        : '结论：存在失败项，断网判据不成立，见上方逐条输出。',
    )
  }
  process.exit(failed === 0 ? 0 : 1)
}
