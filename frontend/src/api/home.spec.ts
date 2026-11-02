import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import {
  listHomeCarousels,
  listHotArticles,
  listLatestArticles,
  listHotDestinations,
  listRecommendArticles,
} from './home'

const Blank = defineComponent({ render: () => null })

const carousel = {
  imgUrl: null,
  targetType: 'ARTICLE',
  targetId: 1,
}
const destinationCarousel = {
  imgUrl: '/uploads/banner.png',
  targetType: 'DESTINATION',
  targetId: 1,
}
const card = {
  id: 11,
  title: '三亚五日自由行',
  coverImg: null,
  authorNickname: '小海',
  viewCount: 500,
  likeCount: 4,
  collectCount: 2,
  commentCount: 4,
  days: 5,
  cost: 3200,
  createTime: '2026-10-01 09:00:00',
}
const destination = {
  id: 1,
  name: '三亚',
  articleCount: 3,
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/home/carousel', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [carousel, destinationCarousel] }),
  ),
  mockHttp.get('http://localhost:3000/api/home/article/hot', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [card] }),
  ),
  mockHttp.get('http://localhost:3000/api/home/article/latest', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [card] }),
  ),
  mockHttp.get('http://localhost:3000/api/home/destination/hot', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [destination] }),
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

describe('首页四区块 api 请求形态', () => {
  it('轮播：路径为 /home/carousel，解包后含两种 targetType 且缺失图保留 null', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/home/carousel', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: [carousel, destinationCarousel],
        })
      }),
    )

    const data = await listHomeCarousels()

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/home/carousel')
    expect(data).toHaveLength(2)
    expect(data[0].imgUrl).toBeNull()
    expect(data[0].targetType).toBe('ARTICLE')
    expect(data[1].targetType).toBe('DESTINATION')
    expect(data[1].targetId).toBe(1)
  })

  it('热门攻略：路径为 /home/article/hot，卡片复用前台列表形态', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/home/article/hot', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [card] })
      }),
    )

    const data = await listHotArticles()

    expect(seen[0].pathname).toBe('/api/home/article/hot')
    expect(data).toHaveLength(1)
    expect(data[0].title).toBe('三亚五日自由行')
    expect(data[0].coverImg).toBeNull()
    expect(data[0].likeCount).toBe(4)
  })

  it('最新发布：路径为 /home/article/latest', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/home/article/latest', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [card] })
      }),
    )

    const data = await listLatestArticles()

    expect(seen[0].pathname).toBe('/api/home/article/latest')
    expect(seen[0].search).toBe('')
    expect(data[0].createTime).toBe('2026-10-01 09:00:00')
  })

  it('热门目的地：路径为 /home/destination/hot，含前台可见攻略数', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/home/destination/hot', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [destination] })
      }),
    )

    const data = await listHotDestinations()

    expect(seen[0].pathname).toBe('/api/home/destination/hot')
    expect(data).toHaveLength(1)
    expect(data[0].name).toBe('三亚')
    expect(data[0].articleCount).toBe(3)
  })

  it('猜你喜欢：路径为 /home/article/recommend，解包后即响应 data 字段', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/home/article/recommend', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [card] })
      }),
    )

    const data = await listRecommendArticles()

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/home/article/recommend')
    expect(seen[0].search).toBe('')
    expect(data).toHaveLength(1)
    expect(data[0].title).toBe('三亚五日自由行')
  })

  it('猜你喜欢：后端返回空数组时正常返回空数组而不是抛错', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/home/article/recommend', () =>
        HttpResponse.json({ code: 200, message: 'success', data: [] }),
      ),
    )

    await expect(listRecommendArticles()).resolves.toEqual([])
  })
})

describe('首页取数错误分发', () => {
  it('500 透出后端业务错误 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/home/article/hot', () =>
        HttpResponse.json(
          { code: 500, message: '服务器开小差了', data: null },
          { status: 500 },
        ),
      ),
    )

    await expect(listHotArticles()).rejects.toThrow('服务器开小差了')
  })
})
