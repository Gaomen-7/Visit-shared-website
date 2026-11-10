#!/usr/bin/env node
/**
 * V1 票 07：三角色关键路径逐态截图（可重放脚本，无第三方依赖）。
 *
 * 前置条件：
 *   1. 后端已启动在 http://127.0.0.1:8080（dev profile，开发库 travel_share）；
 *   2. 前端 Vite dev server 已启动在 http://127.0.0.1:5173（`cd frontend && pnpm dev`）；
 *   3. 开发库处于种子集口径（user 7 / article 17 全表 = 16 未删，含 1 条种子逻辑删样本）。
 *
 * 用法：
 *   node docs/screenshots/capture-screenshots.mjs
 *
 * 可选环境变量：
 *   CHROME_PATH   Chrome 可执行文件路径（默认 Windows 官方安装路径）
 *   APP_BASE      前端地址（默认 http://localhost:5173，与 `pnpm dev` 的默认绑定一致）
 *   APP_API       后端地址（默认 http://127.0.0.1:8080）
 *   SHOT_OUT      输出目录（默认 docs/screenshots）
 *
 * 实现说明：用本机已安装的 Chrome 无头模式 + DevTools Protocol 直连
 * （Node 24 自带 WebSocket / fetch），不引入 puppeteer / playwright。
 * 登录态通过 localStorage 注入（`travel_share_token` / `travel_share_user`，见 src/stores/auth.ts），
 * 与真实登录写入的键完全一致，因此截到的是真实页面而不是拼图。
 */
import { spawn } from 'node:child_process'
import { mkdir, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const CHROME = process.env.CHROME_PATH ?? 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
const BASE = process.env.APP_BASE ?? 'http://localhost:5173'
const API = process.env.APP_API ?? 'http://127.0.0.1:8080'
const OUT = resolve(process.env.SHOT_OUT ?? 'docs/screenshots')
const DEBUG_PORT = 9333
const VIEWPORT = { width: 1440, height: 900 }
/** 种子集口径（seed.sql）：用户 7；攻略全表 17，未删除 16（id 17 是种子内的逻辑删样本）。 */
const SEED_USERS = 7
const SEED_ARTICLES_ALL = 17
const SEED_ARTICLES_VISIBLE = 16

/** 页面加载后额外等待：ECharts / Element Plus 过渡需要一点时间才稳定。 */
const SETTLE_MS = 1800

/** 单条 CDP 命令的超时：Chrome 假死时让脚本失败退出，而不是无限挂起。 */
const CDP_TIMEOUT_MS = 15000

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function login(username, password) {
  const response = await fetch(`${API}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  })
  const json = await response.json()
  if (json.code !== 200 || !json.data?.token) {
    throw new Error(`登录失败：${username} / ${json.message ?? response.status}`)
  }
  return json.data
}

/**
 * 截图前基线核对：开发库必须严格等于种子集口径。
 *
 * 种子集的两个硬数字（来自 backend/src/main/resources/db/seed.sql）：
 *   用户 = 7（1 admin + 6 traveler，全部 deleted=0）
 *   攻略 = 17 全表，其中 1 条是种子内的逻辑删样本（id 17「已删除的旧稿」），故未删除口径 = 16
 *
 * 早先这里写的是 user 8 / article 18，把一次手工注册的残留账号（demo1）和一篇
 * 浏览器冒烟草稿当成了基线 —— 等于守卫永远拦不住下一次残留。现已按种子集纠正。
 * 不满足就失败退出，避免把演示残留数据拍进论文配图。设 SKIP_SEED_CHECK=1 可跳过。
 */
async function assertSeedBaseline(admin) {
  if (process.env.SKIP_SEED_CHECK === '1') return
  const response = await fetch(`${API}/api/admin/stats/overview`, {
    headers: { Authorization: `Bearer ${admin.token}` },
  })
  const json = await response.json()
  const userTotal = json.data?.userTotal
  const articleTotal = json.data?.articleTotal
  if (userTotal !== SEED_USERS || articleTotal !== SEED_ARTICLES_VISIBLE) {
    throw new Error(
      `开发库不在种子集口径：userTotal=${userTotal}（期望 ${SEED_USERS}）、articleTotal=${articleTotal}（期望 ${SEED_ARTICLES_VISIBLE}，未删除口径）。`
      + '请先清理演示残留数据（探针账号 / 测试攻略）再截图。',
    )
  }
  console.log(`种子集口径核对通过：user=${userTotal} / article=${articleTotal}（未删除口径；全表 article=${SEED_ARTICLES_ALL}，含 1 条种子逻辑删样本）`)
}

async function waitForDevtools() {
  for (let i = 0; i < 120; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${DEBUG_PORT}/json/list`)).json()
      const page = list.find((t) => t.type === 'page')
      if (page) return page.webSocketDebuggerUrl
    } catch {
      // Chrome 尚未就绪
    }
    await sleep(250)
  }
  throw new Error('Chrome DevTools 未在 30 秒内就绪')
}

class Cdp {
  constructor(ws) {
    this.ws = ws
    this.seq = 0
    this.pending = new Map()
    ws.onmessage = (event) => {
      const message = JSON.parse(event.data)
      const pending = this.pending.get(message.id)
      if (!pending) return
      this.pending.delete(message.id)
      clearTimeout(pending.timer)
      pending.resolve(message)
    }
    // Chrome 中途退出时让所有在途命令立即失败，而不是永久挂起
    ws.onclose = () => this.failAll(new Error('Chrome 连接已关闭（浏览器可能已退出）'))
    ws.onerror = () => this.failAll(new Error('CDP WebSocket 连接异常'))
  }

  static async connect(url) {
    const ws = new WebSocket(url)
    await new Promise((ok, fail) => {
      ws.onopen = ok
      ws.onerror = () => fail(new Error('CDP WebSocket 连接失败'))
    })
    return new Cdp(ws)
  }

  failAll(error) {
    for (const pending of this.pending.values()) {
      clearTimeout(pending.timer)
      pending.reject(error)
    }
    this.pending.clear()
  }

  send(method, params = {}) {
    const id = ++this.seq
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id)
        reject(new Error(`${method} 超时（${CDP_TIMEOUT_MS}ms 未返回）`))
      }, CDP_TIMEOUT_MS)
      this.pending.set(id, { resolve, reject, timer })
      this.ws.send(JSON.stringify({ id, method, params }))
    }).then((message) => {
      if (message.error) throw new Error(`${method} 失败：${message.error.message}`)
      return message.result ?? {}
    })
  }

  close() {
    this.ws.close()
  }
}

async function evaluate(cdp, expression) {
  const res = await cdp.send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })
  if (res.exceptionDetails) {
    throw new Error(res.exceptionDetails.exception?.description ?? '页面脚本执行失败')
  }
  return res.result?.value
}

async function waitReady(cdp) {
  for (let i = 0; i < 80; i++) {
    try {
      if (await evaluate(cdp, 'document.readyState') === 'complete') return
    } catch {
      // 导航中上下文被替换，重试
    }
    await sleep(200)
  }
  throw new Error('页面在 16 秒内未进入 complete 状态')
}

async function goto(cdp, url) {
  await cdp.send('Page.navigate', { url })
  await waitReady(cdp)
  await sleep(600)
}

/** 与 src/stores/auth.ts 使用同一组键写入登录态；null 表示游客（清空）。 */
async function setSession(cdp, session) {
  if (!session) {
    await evaluate(cdp, 'localStorage.clear()')
    return
  }
  const user = {
    userId: session.userId,
    username: session.username,
    nickname: session.nickname,
    avatar: session.avatar ?? null,
    role: session.role,
  }
  await evaluate(cdp, [
    `localStorage.setItem('travel_share_token', ${JSON.stringify(session.token)})`,
    `localStorage.setItem('travel_share_user', ${JSON.stringify(JSON.stringify(user))})`,
  ].join(';'))
}

async function clickTab(cdp, label) {
  await evaluate(cdp, `(() => {
    const el = [...document.querySelectorAll('.el-tabs__item')]
      .find((i) => i.textContent.trim() === ${JSON.stringify(label)})
    if (!el) throw new Error('找不到 Tab：' + ${JSON.stringify(label)})
    el.click()
  })()`)
}

/** 在登录页填表并提交：用于截「登录后回到原页」的结果态，而不是入口态。 */
async function submitLoginForm(cdp, username, password) {
  await evaluate(cdp, `(() => {
    const inputs = [...document.querySelectorAll('input')]
    const setValue = (el, value) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
      setter.call(el, value)
      el.dispatchEvent(new Event('input', { bubbles: true }))
    }
    setValue(inputs[0], ${JSON.stringify(username)})
    setValue(inputs[1], ${JSON.stringify(password)})
  })()`)
  await clickButton(cdp, '登录')
  await sleep(1600)
}

async function clickButton(cdp, label) {
  await evaluate(cdp, `(() => {
    const el = [...document.querySelectorAll('button')]
      .find((b) => b.textContent.trim() === ${JSON.stringify(label)} && b.offsetParent !== null)
    if (!el) throw new Error('找不到按钮：' + ${JSON.stringify(label)})
    el.click()
  })()`)
}

async function capture(cdp, name, { session, path, settle = SETTLE_MS, action }) {
  await goto(cdp, BASE + '/')
  await setSession(cdp, session)
  await goto(cdp, BASE + path)
  await sleep(settle)
  if (action) {
    await action(cdp)
    await sleep(900)
  }
  await saveFullPage(cdp, name)
  console.log(`saved ${name}.png  <- ${path}`)
}

/**
 * 整页截图：临时把视口拉高到文档高度（上限 3000px），论文配图不会被折叠截断；
 * 拍完恢复标准视口，避免影响下一张。
 */
async function saveFullPage(cdp, name) {
  const height = Math.min(
    Math.max(Number(await evaluate(cdp, 'document.documentElement.scrollHeight')) || 0, VIEWPORT.height),
    3000,
  )
  await cdp.send('Emulation.setDeviceMetricsOverride', {
    width: VIEWPORT.width, height, deviceScaleFactor: 1, mobile: false,
  })
  await sleep(500)
  const shot = await cdp.send('Page.captureScreenshot', { format: 'png' })
  await writeFile(join(OUT, `${name}.png`), Buffer.from(shot.data, 'base64'))
  await cdp.send('Emulation.setDeviceMetricsOverride', {
    width: VIEWPORT.width, height: VIEWPORT.height, deviceScaleFactor: 1, mobile: false,
  })
}

async function main() {
  await mkdir(OUT, { recursive: true })

  console.log('以种子账号登录：admin / traveler_xiaohai')
  const admin = await login('admin', 'admin123')
  const traveler = await login('traveler_xiaohai', 'admin123')

  // 截图前先核对演示数据已回到种子集，避免把探针账号 / 测试攻略拍进论文配图
  await assertSeedBaseline(admin)

  const profileDir = join(tmpdir(), `travel-share-shots-${Date.now()}`)
  const chrome = spawn(CHROME, [
    '--headless=new',
    `--remote-debugging-port=${DEBUG_PORT}`,
    `--user-data-dir=${profileDir}`,
    `--window-size=${VIEWPORT.width},${VIEWPORT.height}`,
    '--force-device-scale-factor=1',
    '--hide-scrollbars',
    '--disable-gpu',
    '--no-first-run',
    '--no-default-browser-check',
    'about:blank',
  ], { stdio: 'ignore' })

  let cdp
  try {
    cdp = await Cdp.connect(await waitForDevtools())
    await cdp.send('Page.enable')
    await cdp.send('Runtime.enable')
    await cdp.send('Emulation.setDeviceMetricsOverride', {
      width: VIEWPORT.width, height: VIEWPORT.height, deviceScaleFactor: 1, mobile: false,
    })

    const browserVersion = (await (await fetch(`http://127.0.0.1:${DEBUG_PORT}/json/version`)).json()).Browser
    console.log(`Chrome: ${browserVersion}`)

    // ---- 游客：浏览 / 列表 / 详情 / 聚合页 / 互动入口跳登录
    await capture(cdp, 'guest-home-01', { session: null, path: '/' })
    await capture(cdp, 'guest-article-list-02', { session: null, path: '/articles' })
    await capture(cdp, 'guest-article-detail-03', { session: null, path: '/article/1' })
    await capture(cdp, 'guest-destination-04', { session: null, path: '/destination/1' })
    // FR-ART-03 ④：组合筛选无结果时的空态（结果态，不是入口态）。
    // 用 route query 直接进筛选态，比模拟输入稳：页面按 keyword 取数，后端返回空 records。
    await capture(cdp, 'guest-article-empty-06', {
      session: null,
      path: '/articles?keyword=zzz-no-match-zzz',
      settle: 2200,
    })
    await capture(cdp, 'guest-login-redirect-05', { session: null, path: '/login?redirect=/article/1' })

    // ---- 注册用户（种子作者 traveler_xiaohai）：注册页 / 发布提交 / 我的发布 / 个人中心 / 收藏 / 互动
    await capture(cdp, 'user-register-01', { session: null, path: '/register' })
    // FR-REC-01 ⑤：登录用户首页出现「猜你喜欢」推荐区块（游客首页无此区块）
    await capture(cdp, 'user-home-recommend-07', { session: traveler, path: '/' })
    await capture(cdp, 'user-publish-form-02', { session: traveler, path: '/article/new' })
    await capture(cdp, 'user-my-articles-03', { session: traveler, path: '/user/articles' })
    await capture(cdp, 'user-profile-04', { session: traveler, path: '/user/profile' })
    await capture(cdp, 'user-collection-05', {
      session: traveler,
      path: '/user/profile',
      action: (c) => clickTab(c, '我的收藏'),
    })
    await capture(cdp, 'user-article-detail-interact-06', { session: traveler, path: '/article/2' })
    // FR-ART-04 ④：游客在详情页点互动 → 跳登录 → 登录成功后真的回到原详情页（结果态）
    await capture(cdp, 'guest-login-return-07', {
      session: null,
      path: '/login?redirect=/article/1',
      action: async (c) => {
        await submitLoginForm(c, 'traveler_xiaohai', 'admin123')
        await sleep(1200)
      },
    })

    // ---- 管理员：看板 / 审核工作台 / 理由留痕 / 数据分析 / 用户 / 评论 / 轮播 / Knife4j
    await capture(cdp, 'admin-dashboard-01', { session: admin, path: '/admin/dashboard' })
    await capture(cdp, 'admin-audit-pending-02', { session: admin, path: '/admin/audit' })
    await capture(cdp, 'admin-audit-reason-03', {
      session: admin,
      path: '/admin/audit',
      action: async (c) => {
        await clickTab(c, '下架')
        await sleep(800)
        await clickButton(c, '查看')
      },
    })
    await capture(cdp, 'admin-analysis-04', { session: admin, path: '/admin/analysis', settle: 2600 })
    await capture(cdp, 'admin-users-05', { session: admin, path: '/admin/users' })
    await capture(cdp, 'admin-comments-06', { session: admin, path: '/admin/comments' })
    await capture(cdp, 'admin-carousels-07', { session: admin, path: '/admin/carousels' })

    // ---- NFR-07：Knife4j 接口文档实机打开（后端直连，不经 Vite）
    await cdp.send('Page.navigate', { url: `${API}/doc.html` })
    await waitReady(cdp)
    await sleep(2600)
    await saveFullPage(cdp, 'admin-knife4j-08')
    console.log('saved admin-knife4j-08.png  <- /doc.html')

    console.log(`\n完成：输出目录 ${OUT}；Chrome ${browserVersion}`)
  } finally {
    cdp?.close()
    chrome.kill()
    // 无头 Chrome 会派生渲染子进程；结束后顺手清掉临时 profile，不留垃圾目录
    await new Promise((done) => {
      const killer = spawn('taskkill', ['/PID', String(chrome.pid), '/T', '/F'], { stdio: 'ignore' })
      killer.on('exit', done)
      killer.on('error', done)
    })
    await rm(profileDir, { recursive: true, force: true }).catch(() => {})
  }
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
