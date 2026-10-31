import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import { getDestination, pageDestinationArticles } from './destination'

const Blank = defineComponent({ render: () => null })

const card = {
  id: 11,
  title: '三亚亲子四日',
  coverImg: null,
  authorNickname: '旅行者',
  viewCount: 120,
  likeCount: 18,
  collectCount: 9,
  commentCount: 4,
  days: 4,
  cost: 2000,
  createTime: '2026-10-01 09:00:00',
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/destination/1', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: { id: 1, name: '三亚', coverImg: null, intro: '热带海滨' },
    }),
  ),
  mockHttp.get('http://localhost:3000/api/destination/1/article/page', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: { records: [card], total: 1, pages: 1 },
    }),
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

describe('目的地聚合页取数', () => {
  it('简介取数：路径为 /destination/{id}，统一信封解包后保留 null 封面', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/destination/1', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { id: 1, name: '三亚', coverImg: null, intro: '热带海滨' },
        })
      }),
    )

    const detail = await getDestination(1)

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/destination/1')
    expect(detail.name).toBe('三亚')
    expect(detail.coverImg).toBeNull()
    expect(detail.intro).toBe('热带海滨')
  })

  it('攻略分页：路径为 /destination/{id}/article/page，参数 pageNum/pageSize/sort 按查询串传出', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/destination/1/article/page', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { records: [card], total: 1, pages: 1 },
        })
      }),
    )

    const data = await pageDestinationArticles(1, { pageNum: 2, pageSize: 20, sort: 'hot' })

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/destination/1/article/page')
    expect(seen[0].searchParams.get('pageNum')).toBe('2')
    expect(seen[0].searchParams.get('pageSize')).toBe('20')
    expect(seen[0].searchParams.get('sort')).toBe('hot')
    expect(data.records).toHaveLength(1)
    expect(data.records[0].title).toBe('三亚亲子四日')
    expect(data.records[0].coverImg).toBeNull()
    expect(data.total).toBe(1)
    expect(data.pages).toBe(1)
  })

  it('攻略分页：不传参时查询串为空，默认排序与分页由后端归一化', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/destination/1/article/page', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { records: [card], total: 1, pages: 1 },
        })
      }),
    )

    await pageDestinationArticles(1, {})

    expect(seen[0].search).toBe('')
  })
})

describe('目的地聚合页错误分发', () => {
  it('404 透出「内容不存在或不可见」口径', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/destination/999/article/page', () =>
        HttpResponse.json(
          { code: 404, message: '内容不存在或不可见', data: null },
          { status: 404 },
        ),
      ),
    )

    await expect(pageDestinationArticles(999, {})).rejects.toThrow('内容不存在或不可见')
  })

  it('400 非法排序参数透出后端业务错误 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/destination/1/article/page', () =>
        HttpResponse.json(
          { code: 400, message: 'sort 只支持 latest 或 hot', data: null },
          { status: 400 },
        ),
      ),
    )

    await expect(pageDestinationArticles(1, { sort: 'hot' })).rejects.toThrow('sort 只支持')
  })
})
