import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import { createAdminTag, deleteAdminTag, listAdminTags, renameAdminTag } from './adminTag'

const Blank = defineComponent({ render: () => null })

const seedRow = { id: 1, name: '海岛', deleted: 0, createTime: '2026-10-01 09:00:00' }
const deletedRow = { id: 11, name: '下线标签', deleted: 1, createTime: '2026-10-02 09:00:00' }

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/tag/list', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [seedRow, deletedRow] }),
  ),
  mockHttp.post('http://localhost:3000/api/admin/tag', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: { id: 12, name: '新标签', deleted: 0, createTime: '2026-10-03 09:00:00' },
    }),
  ),
  mockHttp.put('http://localhost:3000/api/admin/tag/12', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: { id: 12, name: '改名标签', deleted: 0, createTime: '2026-10-03 09:00:00' },
    }),
  ),
  mockHttp.delete('http://localhost:3000/api/admin/tag/12', () =>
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

describe('后台标签 api 请求形态', () => {
  it('GET 全量列表：路径为 /admin/tag/list，解包后含已删标注', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/tag/list', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [seedRow, deletedRow] })
      }),
    )

    const data = await listAdminTags()

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/tag/list')
    expect(data).toHaveLength(2)
    expect(data[0].name).toBe('海岛')
    expect(data[0].deleted).toBe(0)
    expect(data[1].deleted).toBe(1)
  })

  it('POST 新增：路径为 /admin/tag，body 为 {name}，返回新行', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.post('http://localhost:3000/api/admin/tag', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { id: 12, name: '新标签', deleted: 0, createTime: '2026-10-03 09:00:00' },
        })
      }),
    )

    const created = await createAdminTag('新标签')

    expect(bodies).toEqual([{ name: '新标签' }])
    expect(created.id).toBe(12)
    expect(created.name).toBe('新标签')
  })

  it('PUT 改名：方法 PUT、路径为 /admin/tag/{id}、body 为 {name}', async () => {
    const methods: string[] = []
    const bodies: unknown[] = []
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/tag/12', async ({ request }) => {
        methods.push(request.method)
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { id: 12, name: '改名标签', deleted: 0, createTime: '2026-10-03 09:00:00' },
        })
      }),
    )

    const renamed = await renameAdminTag(12, '改名标签')

    expect(methods).toEqual(['PUT'])
    expect(bodies).toEqual([{ name: '改名标签' }])
    expect(renamed.name).toBe('改名标签')
  })

  it('DELETE 逻辑删：方法 DELETE、路径为 /admin/tag/{id}', async () => {
    const methods: string[] = []
    server.use(
      mockHttp.delete('http://localhost:3000/api/admin/tag/12', ({ request }) => {
        methods.push(request.method)
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await deleteAdminTag(12)

    expect(methods).toEqual(['DELETE'])
  })
})

describe('后台标签 api 错误分发', () => {
  it('400 同名判重透出后端业务错误 message', async () => {
    server.use(
      mockHttp.post('http://localhost:3000/api/admin/tag', () =>
        HttpResponse.json(
          { code: 400, message: '标签名称已存在', data: null },
          { status: 400 },
        ),
      ),
    )

    await expect(createAdminTag('海岛')).rejects.toThrow('标签名称已存在')
  })

  it('403 非管理员访问透出无权限 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/tag/list', () =>
        HttpResponse.json(
          { code: 403, message: '无权限访问该资源', data: null },
          { status: 403 },
        ),
      ),
    )

    await expect(listAdminTags()).rejects.toThrow('无权限访问该资源')
  })
})
