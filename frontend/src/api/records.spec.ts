import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { http, installInterceptors } from './http'
import { pageMyCollects, pageMyComments, pageMyLikes } from './records'

// 网络层打桩（MSW）：只验证三列表的请求路径与分页参数形态，不 mock 组件或业务模块内部。
const seen: Record<string, URLSearchParams> = {}

const Blank = defineComponent({ render: () => null })

const router = createRouter({
  history: createMemoryHistory(),
  routes: [
    { path: '/', component: Blank },
    { path: '/user/profile', component: Blank },
    { path: '/login', component: Blank },
  ],
})

// 与 main.ts 同一套分发：给 api 模块实际使用的共享 http 实例装上拦截器
// （请求带 Token、响应解包统一信封），因此这里断言的是真实调用链而非另建的客户端。
installInterceptors(http, router)

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/user/collect/page', ({ request }) => {
    seen.collect = new URL(request.url).searchParams
    return HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        records: [
          {
            articleId: 7,
            title: '川西七日',
            coverImg: '/uploads/c.png',
            authorNickname: '阿澜',
            recordTime: '2026-10-05 11:00:00',
          },
        ],
        total: 1,
        pages: 1,
      },
    })
  }),
  mockHttp.get('http://localhost:3000/api/user/like/page', ({ request }) => {
    seen.like = new URL(request.url).searchParams
    return HttpResponse.json({
      code: 200,
      message: 'success',
      data: { records: [], total: 0, pages: 0 },
    })
  }),
  mockHttp.get('http://localhost:3000/api/user/comment/page', ({ request }) => {
    seen.comment = new URL(request.url).searchParams
    return HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        records: [
          {
            commentId: 3,
            articleId: 7,
            articleTitle: '川西七日',
            articleCoverImg: null,
            content: '很棒的行程',
            commentTime: '2026-10-06 09:00:00',
          },
        ],
        total: 1,
        pages: 1,
      },
    })
  }),
)

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }))
beforeEach(() => {
  setActivePinia(createPinia())
  localStorage.clear()
  localStorage.setItem('travel_share_token', 'fake-token')
})
afterEach(() => server.resetHandlers())
afterAll(() => server.close())

describe('个人中心三列表请求形态', () => {
  it('我的收藏：GET /user/collect/page，带 pageNum 与 pageSize', async () => {
    const data = await pageMyCollects({ pageNum: 2, pageSize: 10 })

    expect(seen.collect?.get('pageNum')).toBe('2')
    expect(seen.collect?.get('pageSize')).toBe('10')
    expect(data.total).toBe(1)
    expect(data.records[0].articleId).toBe(7)
    expect(data.records[0].recordTime).toBe('2026-10-05 11:00:00')
    expect(data.records[0].authorNickname).toBe('阿澜')
  })

  it('我的点赞：GET /user/like/page，空列表也解包成 records/total/pages', async () => {
    const data = await pageMyLikes({ pageNum: 1, pageSize: 10 })

    expect(seen.like?.get('pageNum')).toBe('1')
    expect(seen.like?.get('pageSize')).toBe('10')
    // 前端不传作者参数：user_id 由后端从 Token 解析。
    expect(seen.like?.has('userId')).toBe(false)
    expect(data.records).toEqual([])
    expect(data.total).toBe(0)
    expect(data.pages).toBe(0)
  })

  it('评论记录：GET /user/comment/page，六件字段原样解包', async () => {
    const data = await pageMyComments({ pageNum: 1, pageSize: 10 })

    expect(seen.comment?.get('pageNum')).toBe('1')
    expect(seen.comment?.get('pageSize')).toBe('10')
    expect(data.records[0].commentId).toBe(3)
    expect(data.records[0].articleId).toBe(7)
    expect(data.records[0].articleTitle).toBe('川西七日')
    expect(data.records[0].articleCoverImg).toBeNull()
    expect(data.records[0].content).toBe('很棒的行程')
    expect(data.records[0].commentTime).toBe('2026-10-06 09:00:00')
  })
})
