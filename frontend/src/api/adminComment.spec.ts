import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import { deleteAdminComment, pageAdminComments } from './adminComment'

const Blank = defineComponent({ render: () => null })

const card = {
  id: 12,
  content: '这条评论涉嫌广告',
  authorNickname: '小海',
  authorUsername: 'traveler_xiaohai',
  articleId: 42,
  articleTitle: '三天两夜厦门行',
  articleStatus: 2,
  articleDeleted: 0,
  deleted: 0,
  createTime: '2026-10-01 10:00:00',
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/comment/page', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: { records: [card], total: 1, pages: 1 },
    }),
  ),
  mockHttp.delete('http://localhost:3000/api/admin/comment/12', () =>
    HttpResponse.json({ code: 200, message: 'success', data: null }),
  ),
)

beforeAll(() => {
  server.listen({ onUnhandledRequest: 'error' })
  // api 模块共用模块级 http 实例；测试里换成绝对 baseURL，MSW 才拦得到。
  apiHttp.defaults.baseURL = 'http://localhost:3000/api'
  setActivePinia(createPinia())
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: Blank },
      { path: '/login', component: Blank },
    ],
  })
  installInterceptors(apiHttp, router)
})
afterEach(() => server.resetHandlers())
afterAll(() => server.close())

describe('后台评论 api 请求形态', () => {
  it('GET 分页：路径为 /admin/comment/page，参数带 pageNum / pageSize / keyword，解包后含所属攻略与删除旗标', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/comment/page', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { records: [card], total: 1, pages: 1 },
        })
      }),
    )

    const data = await pageAdminComments({ pageNum: 2, pageSize: 10, keyword: '广告' })

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/comment/page')
    expect(seen[0].searchParams.get('pageNum')).toBe('2')
    expect(seen[0].searchParams.get('pageSize')).toBe('10')
    expect(seen[0].searchParams.get('keyword')).toBe('广告')
    expect(data.records[0].content).toBe('这条评论涉嫌广告')
    expect(data.records[0].authorUsername).toBe('traveler_xiaohai')
    expect(data.records[0].articleId).toBe(42)
    expect(data.records[0].articleDeleted).toBe(0)
    expect(data.records[0].deleted).toBe(0)
    expect(data.total).toBe(1)
  })

  it('DELETE 删除：方法 DELETE、路径为 /admin/comment/{id}', async () => {
    const methods: string[] = []
    server.use(
      mockHttp.delete('http://localhost:3000/api/admin/comment/12', ({ request }) => {
        methods.push(request.method)
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await deleteAdminComment(12)

    expect(methods).toEqual(['DELETE'])
  })
})

describe('后台评论 api 错误分发', () => {
  it('400 重复删除透出后端业务错误 message', async () => {
    server.use(
      mockHttp.delete('http://localhost:3000/api/admin/comment/12', () =>
        HttpResponse.json(
          { code: 400, message: '评论不存在或已删除', data: null },
          { status: 400 },
        ),
      ),
    )

    await expect(deleteAdminComment(12)).rejects.toThrow('评论不存在或已删除')
  })

  it('403 非管理员访问透出无权限 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/comment/page', () =>
        HttpResponse.json(
          { code: 403, message: '无权限访问该资源', data: null },
          { status: 403 },
        ),
      ),
    )

    await expect(pageAdminComments({ pageNum: 1, pageSize: 10 })).rejects.toThrow('无权限访问该资源')
  })
})
