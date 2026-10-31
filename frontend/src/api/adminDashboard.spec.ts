import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import { getAdminOverview } from './adminDashboard'

const Blank = defineComponent({ render: () => null })

const overviewPayload = {
  userTotal: 12,
  articleTotal: 20,
  todayNewUsers: 2,
  todayNewArticles: 3,
  statusDistribution: { draft: 4, pending: 3, approved: 9, rejected: 2, off: 2 },
  topArticles: [
    { id: 9, title: '晨光里的海边', likeCount: 12, collectCount: 5, heatScore: 17 },
    { id: 7, title: '山城慢行', likeCount: 8, collectCount: 4, heatScore: 12 },
  ],
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/stats/overview', () =>
    HttpResponse.json({ code: 200, message: 'success', data: overviewPayload }),
  ),
)

beforeAll(() => {
  server.listen({ onUnhandledRequest: 'error' })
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

describe('后台看板 api 请求形态', () => {
  it('GET 看板聚合：路径为 /admin/stats/overview，统一信封解包后字段齐全', async () => {
    const seen: URL[] = []
    const methods: string[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/stats/overview', ({ request }) => {
        seen.push(new URL(request.url))
        methods.push(request.method)
        return HttpResponse.json({ code: 200, message: 'success', data: overviewPayload })
      }),
    )

    const data = await getAdminOverview()

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/stats/overview')
    expect(methods).toEqual(['GET'])
    expect(data.userTotal).toBe(12)
    expect(data.articleTotal).toBe(20)
    expect(data.todayNewUsers).toBe(2)
    expect(data.todayNewArticles).toBe(3)
    expect(data.statusDistribution).toEqual({
      draft: 4,
      pending: 3,
      approved: 9,
      rejected: 2,
      off: 2,
    })
    expect(data.topArticles).toHaveLength(2)
    expect(data.topArticles[0].heatScore).toBe(17)
  })
})

describe('后台看板 api 错误分发', () => {
  it('403 非管理员访问透出无权限 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/stats/overview', () =>
        HttpResponse.json(
          { code: 403, message: '无权限访问该资源', data: null },
          { status: 403 },
        ),
      ),
    )

    await expect(getAdminOverview()).rejects.toThrow('无权限访问该资源')
  })

  it('401 未登录透出登录失效 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/stats/overview', () =>
        HttpResponse.json(
          { code: 401, message: '未登录或登录状态已失效', data: null },
          { status: 401 },
        ),
      ),
    )

    await expect(getAdminOverview()).rejects.toThrow('未登录或登录状态已失效')
  })
})
