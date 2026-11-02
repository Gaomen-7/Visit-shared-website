import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import {
  getAnalysisActiveHour,
  getAnalysisDestinationRank,
  getAnalysisOverview,
  getAnalysisTagCloud,
  getAnalysisTopArticles,
  getAnalysisTrend,
} from './adminAnalysis'

const Blank = defineComponent({ render: () => null })

const trendPayload = {
  range: '7d',
  dates: ['2026-10-27', '2026-10-28', '2026-10-29', '2026-10-30', '2026-10-31', '2026-11-01', '2026-11-02'],
  articleCounts: [0, 2, 0, 1, 3, 0, 1],
  userCounts: [1, 0, 0, 2, 0, 1, 3],
  likeCounts: [0, 3, 1, 0, 2, 4, 1],
  collectCounts: [1, 0, 0, 2, 0, 1, 2],
  commentCounts: [0, 1, 2, 0, 1, 0, 3],
}

const overviewPayload = {
  range: '30d',
  articleTotal: 20,
  statusDistribution: { draft: 4, pending: 3, approved: 9, rejected: 2, off: 2 },
  userStatusDistribution: { enabled: 17, disabled: 3 },
  activeUsers: [
    {
      userId: 3,
      nickname: '小海',
      articleCount: 4,
      likeCount: 6,
      collectCount: 3,
      commentCount: 2,
      activityScore: 15,
    },
    {
      userId: 8,
      nickname: '山城旅人',
      articleCount: 2,
      likeCount: 4,
      collectCount: 2,
      commentCount: 1,
      activityScore: 9,
    },
  ],
  interactionRate: 0.04,
  contentProfile: { tagCount: 6, destinationCount: 5 },
}

const topArticlesPayload = {
  range: '30d',
  articles: [
    { id: 9, title: '晨光里的海边', likeCount: 12, collectCount: 5, heatScore: 17 },
    { id: 7, title: '山城慢行', likeCount: 8, collectCount: 4, heatScore: 12 },
  ],
}

const tagCloudPayload = {
  range: '30d',
  tags: [
    { name: '海岛', value: 4 },
    { name: '美食', value: 3 },
    { name: '徒步', value: 2 },
  ],
}

const destinationRankPayload = {
  range: '30d',
  destinations: [
    { destinationId: 3, name: '云南', count: 5 },
    { destinationId: 1, name: '三亚', count: 3 },
  ],
}

const activeHourPayload = {
  range: '7d',
  weekdays: [0, 1, 2, 3, 4, 5, 6],
  hours: Array.from({ length: 24 }, (_, hour) => hour),
  cells: [
    { weekday: 0, hour: 9, count: 2 },
    { weekday: 5, hour: 20, count: 1 },
  ],
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/analysis/trend', () =>
    HttpResponse.json({ code: 200, message: 'success', data: trendPayload }),
  ),
  mockHttp.get('http://localhost:3000/api/admin/analysis/overview', () =>
    HttpResponse.json({ code: 200, message: 'success', data: overviewPayload }),
  ),
  mockHttp.get('http://localhost:3000/api/admin/analysis/topArticles', () =>
    HttpResponse.json({ code: 200, message: 'success', data: topArticlesPayload }),
  ),
  mockHttp.get('http://localhost:3000/api/admin/analysis/tagCloud', () =>
    HttpResponse.json({ code: 200, message: 'success', data: tagCloudPayload }),
  ),
  mockHttp.get('http://localhost:3000/api/admin/analysis/destinationRank', () =>
    HttpResponse.json({ code: 200, message: 'success', data: destinationRankPayload }),
  ),
  mockHttp.get('http://localhost:3000/api/admin/analysis/activeHour', () =>
    HttpResponse.json({ code: 200, message: 'success', data: activeHourPayload }),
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

describe('数据分析 api 请求形态', () => {
  it('GET 趋势：路径为 /admin/analysis/trend，range 随请求发出，统一信封解包后字段齐全', async () => {
    const seen: URL[] = []
    const methods: string[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/trend', ({ request }) => {
        seen.push(new URL(request.url))
        methods.push(request.method)
        return HttpResponse.json({ code: 200, message: 'success', data: trendPayload })
      }),
    )

    const data = await getAnalysisTrend('7d')

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/analysis/trend')
    expect(seen[0].searchParams.get('range')).toBe('7d')
    expect(methods).toEqual(['GET'])
    expect(data.range).toBe('7d')
    expect(data.dates).toHaveLength(7)
    expect(data.articleCounts).toEqual([0, 2, 0, 1, 3, 0, 1])
    expect(data.userCounts).toEqual([1, 0, 0, 2, 0, 1, 3])
    expect(data.likeCounts).toEqual([0, 3, 1, 0, 2, 4, 1])
    expect(data.collectCounts).toEqual([1, 0, 0, 2, 0, 1, 2])
    expect(data.commentCounts).toEqual([0, 1, 2, 0, 1, 0, 3])
  })

  it('不传 range 时请求不带该参数，由后端取默认值', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/trend', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: trendPayload })
      }),
    )

    await getAnalysisTrend()

    expect(seen).toHaveLength(1)
    expect(seen[0].searchParams.has('range')).toBe(false)
    expect(seen[0].search).toBe('')
  })

  it('GET 总览：路径为 /admin/analysis/overview，range 随请求发出，解包后总数与五态齐全', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/overview', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: overviewPayload })
      }),
    )

    const data = await getAnalysisOverview('30d')

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/analysis/overview')
    expect(seen[0].searchParams.get('range')).toBe('30d')
    expect(data.articleTotal).toBe(20)
    expect(data.statusDistribution).toEqual({
      draft: 4,
      pending: 3,
      approved: 9,
      rejected: 2,
      off: 2,
    })
    expect(data.userStatusDistribution).toEqual({ enabled: 17, disabled: 3 })
    expect(data.interactionRate).toBe(0.04)
    expect(data.contentProfile).toEqual({ tagCount: 6, destinationCount: 5 })
    expect(data.activeUsers).toHaveLength(2)
    expect(data.activeUsers[0]).toEqual({
      userId: 3,
      nickname: '小海',
      articleCount: 4,
      likeCount: 6,
      collectCount: 3,
      commentCount: 2,
      activityScore: 15,
    })
  })

  it('GET 热门 TOP10：路径为 /admin/analysis/topArticles，range 随请求发出，解包后榜单字段齐全', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/topArticles', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: topArticlesPayload })
      }),
    )

    const data = await getAnalysisTopArticles('7d')

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/analysis/topArticles')
    expect(seen[0].searchParams.get('range')).toBe('7d')
    expect(data.articles).toHaveLength(2)
    expect(data.articles[0].heatScore).toBe(17)
  })

  it('GET 标签词云：路径为 /admin/analysis/tagCloud，range 随请求发出，解包后每项 {name, value}', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/tagCloud', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: tagCloudPayload })
      }),
    )

    const data = await getAnalysisTagCloud('30d')

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/analysis/tagCloud')
    expect(seen[0].searchParams.get('range')).toBe('30d')
    expect(data.tags).toEqual([
      { name: '海岛', value: 4 },
      { name: '美食', value: 3 },
      { name: '徒步', value: 2 },
    ])
  })

  it('GET 目的地热度：路径为 /admin/analysis/destinationRank，range 随请求发出，解包后榜单齐全', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/destinationRank', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: destinationRankPayload })
      }),
    )

    const data = await getAnalysisDestinationRank('7d')

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/analysis/destinationRank')
    expect(seen[0].searchParams.get('range')).toBe('7d')
    expect(data.destinations).toEqual([
      { destinationId: 3, name: '云南', count: 5 },
      { destinationId: 1, name: '三亚', count: 3 },
    ])
  })

  it('GET 发布时段热力：路径为 /admin/analysis/activeHour，range 随请求发出，解包后坐标轴与格子齐全', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/analysis/activeHour', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: activeHourPayload })
      }),
    )

    const data = await getAnalysisActiveHour('7d')

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/analysis/activeHour')
    expect(seen[0].searchParams.get('range')).toBe('7d')
    expect(data.range).toBe('7d')
    expect(data.weekdays).toEqual([0, 1, 2, 3, 4, 5, 6])
    expect(data.hours).toHaveLength(24)
    expect(data.cells).toEqual([
      { weekday: 0, hour: 9, count: 2 },
      { weekday: 5, hour: 20, count: 1 },
    ])
  })
})
