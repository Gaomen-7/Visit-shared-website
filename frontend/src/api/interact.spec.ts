import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { http, installInterceptors } from './http'
import {
  collectArticle,
  likeArticle,
  uncollectArticle,
  unlikeArticle,
} from './interact'

const Blank = defineComponent({ render: () => null })

const router = createRouter({
  history: createMemoryHistory(),
  routes: [
    { path: '/', component: Blank },
    { path: '/article/:id', component: Blank },
    { path: '/login', component: Blank },
  ],
})

// 网络层打桩（MSW）：只观察请求方法、路径形态与响应解包，不 mock 组件或业务模块内部。
const server = setupServer()

beforeAll(() => {
  setActivePinia(createPinia())
  // 共享 http 实例的拦截器只在应用入口安装；这里补装，才能验证「信封解包后直接给 data」这一层。
  installInterceptors(http, router)
  server.listen({ onUnhandledRequest: 'error' })
})
afterEach(() => {
  server.resetHandlers()
  localStorage.clear()
})
afterAll(() => server.close())

describe('点赞', () => {
  it('POST /api/like/{articleId} 成功并解包出最新 likeCount', async () => {
    let seenMethod = ''
    let seenPath = ''
    server.use(
      mockHttp.post('http://localhost:3000/api/like/:articleId', ({ request, params }) => {
        seenMethod = request.method
        seenPath = new URL(request.url).pathname
        expect(params.articleId).toBe('7')
        return HttpResponse.json({ code: 200, message: 'success', data: { likeCount: 1 } })
      }),
    )

    await expect(likeArticle(7)).resolves.toEqual({ likeCount: 1 })
    expect(seenMethod).toBe('POST')
    expect(seenPath).toBe('/api/like/7')
  })

  it('DELETE /api/like/{articleId} 成功并解包出最新 likeCount', async () => {
    let seenMethod = ''
    server.use(
      mockHttp.delete('http://localhost:3000/api/like/:articleId', ({ request }) => {
        seenMethod = request.method
        return HttpResponse.json({ code: 200, message: 'success', data: { likeCount: 0 } })
      }),
    )

    await expect(unlikeArticle(7)).resolves.toEqual({ likeCount: 0 })
    expect(seenMethod).toBe('DELETE')
  })

  it('重复点赞 400 → reject 且带后端中文提示', async () => {
    server.use(
      mockHttp.post('http://localhost:3000/api/like/:articleId', () =>
        HttpResponse.json({ code: 400, message: '已点赞', data: null }, { status: 400 }),
      ),
    )

    await expect(likeArticle(7)).rejects.toThrow('已点赞')
  })
})

describe('收藏', () => {
  it('POST /api/collect/{articleId} 成功并解包出最新 collectCount', async () => {
    let seenMethod = ''
    let seenPath = ''
    server.use(
      mockHttp.post('http://localhost:3000/api/collect/:articleId', ({ request }) => {
        seenMethod = request.method
        seenPath = new URL(request.url).pathname
        return HttpResponse.json({ code: 200, message: 'success', data: { collectCount: 1 } })
      }),
    )

    await expect(collectArticle(9)).resolves.toEqual({ collectCount: 1 })
    expect(seenMethod).toBe('POST')
    expect(seenPath).toBe('/api/collect/9')
  })

  it('DELETE /api/collect/{articleId} 成功并解包出最新 collectCount', async () => {
    let seenMethod = ''
    server.use(
      mockHttp.delete('http://localhost:3000/api/collect/:articleId', ({ request }) => {
        seenMethod = request.method
        return HttpResponse.json({ code: 200, message: 'success', data: { collectCount: 0 } })
      }),
    )

    await expect(uncollectArticle(9)).resolves.toEqual({ collectCount: 0 })
    expect(seenMethod).toBe('DELETE')
  })

  it('重复收藏 400 → reject 且带后端中文提示', async () => {
    server.use(
      mockHttp.post('http://localhost:3000/api/collect/:articleId', () =>
        HttpResponse.json({ code: 400, message: '已收藏', data: null }, { status: 400 }),
      ),
    )

    await expect(collectArticle(9)).rejects.toThrow('已收藏')
  })
})
