import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import { createComment, deleteComment, pageComments } from './comment'

const Blank = defineComponent({ render: () => null })

// 网络层打桩（MSW），不 mock 组件或业务模块内部；口径照抄 http.spec.ts。
const server = setupServer(
  mockHttp.get('http://localhost:3000/api/comment', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        records: [
          {
            id: 11,
            content: '正序第一条',
            authorNickname: '旅行者甲',
            authorAvatar: null,
            createTime: '2026-10-01 09:00:00',
            mine: false,
          },
        ],
        total: 1,
        pages: 1,
      },
    }),
  ),
  mockHttp.post('http://localhost:3000/api/comment', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        id: 12,
        content: '刚发表的评论',
        authorNickname: '旅行者乙',
        authorAvatar: '/uploads/a.png',
        createTime: '2026-10-01 09:30:00',
        mine: true,
      },
    }),
  ),
  mockHttp.delete('http://localhost:3000/api/comment/:id', () =>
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

describe('评论 api 请求形态', () => {
  it('GET 分页：路径与查询参数为 articleId / pageNum / pageSize，响应形态为 PageResult', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/comment', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            records: [
              {
                id: 11,
                content: '正序第一条',
                authorNickname: '旅行者甲',
                authorAvatar: null,
                createTime: '2026-10-01 09:00:00',
                mine: false,
              },
            ],
            total: 1,
            pages: 1,
          },
        })
      }),
    )

    const data = await pageComments({ articleId: 7, pageNum: 2, pageSize: 10 })

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/comment')
    expect(seen[0].searchParams.get('articleId')).toBe('7')
    expect(seen[0].searchParams.get('pageNum')).toBe('2')
    expect(seen[0].searchParams.get('pageSize')).toBe('10')
    expect(data.records[0].content).toBe('正序第一条')
    expect(data.total).toBe(1)
    expect(data.pages).toBe(1)
  })

  it('POST 发表：body 为 {articleId, content}，返回 mine = true 的条目', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.post('http://localhost:3000/api/comment', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            id: 12,
            content: '刚发表的评论',
            authorNickname: '旅行者乙',
            authorAvatar: '/uploads/a.png',
            createTime: '2026-10-01 09:30:00',
            mine: true,
          },
        })
      }),
    )

    const created = await createComment({ articleId: 7, content: '刚发表的评论' })

    expect(bodies).toEqual([{ articleId: 7, content: '刚发表的评论' }])
    expect(created.id).toBe(12)
    expect(created.mine).toBe(true)
  })

  it('DELETE 自删：路径为 /comment/{id}', async () => {
    const paths: string[] = []
    server.use(
      mockHttp.delete('http://localhost:3000/api/comment/:id', ({ request }) => {
        paths.push(new URL(request.url).pathname)
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await deleteComment(12)

    expect(paths).toEqual(['/api/comment/12'])
  })
})

describe('评论 api 错误分发', () => {
  it('400 业务拒绝（空内容）透出后端 message', async () => {
    server.use(
      mockHttp.post('http://localhost:3000/api/comment', () =>
        HttpResponse.json({ code: 400, message: '评论内容不能为空', data: null }, { status: 400 }),
      ),
    )

    await expect(createComment({ articleId: 7, content: '   ' })).rejects.toThrow('评论内容不能为空')
  })

  it('403 删他人评论透出无权限 message', async () => {
    server.use(
      mockHttp.delete('http://localhost:3000/api/comment/:id', () =>
        HttpResponse.json({ code: 403, message: '无权限删除该评论', data: null }, { status: 403 }),
      ),
    )

    await expect(deleteComment(12)).rejects.toThrow('无权限删除该评论')
  })
})
