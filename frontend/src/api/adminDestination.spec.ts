import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import {
  createAdminDestination,
  deleteAdminDestination,
  listAdminDestinations,
  updateAdminDestination,
} from './adminDestination'

const Blank = defineComponent({ render: () => null })

const seedRow = {
  id: 1,
  name: '三亚',
  coverImg: null,
  intro: '热带海滨',
  sort: 1,
  deleted: 0,
  createTime: '2026-10-01 09:00:00',
}
const deletedRow = {
  id: 8,
  name: '下线目的地',
  coverImg: '/uploads/old.png',
  intro: '已下线',
  sort: 99,
  deleted: 1,
  createTime: '2026-10-02 09:00:00',
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/destination/list', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [seedRow, deletedRow] }),
  ),
  mockHttp.post('http://localhost:3000/api/admin/destination', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        id: 9,
        name: '新目的地',
        coverImg: '/uploads/new.png',
        intro: '新简介',
        sort: 0,
        deleted: 0,
        createTime: '2026-10-03 09:00:00',
      },
    }),
  ),
  mockHttp.put('http://localhost:3000/api/admin/destination/9', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        id: 9,
        name: '改名目的地',
        coverImg: null,
        intro: '编辑后简介',
        sort: 5,
        deleted: 0,
        createTime: '2026-10-03 09:00:00',
      },
    }),
  ),
  mockHttp.delete('http://localhost:3000/api/admin/destination/9', () =>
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

describe('后台目的地 api 请求形态', () => {
  it('GET 全量列表：路径为 /admin/destination/list，解包后含已删标注', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/destination/list', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [seedRow, deletedRow] })
      }),
    )

    const data = await listAdminDestinations()

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/destination/list')
    expect(data).toHaveLength(2)
    expect(data[0].name).toBe('三亚')
    expect(data[0].deleted).toBe(0)
    expect(data[1].deleted).toBe(1)
  })

  it('POST 新增：路径为 /admin/destination，body 为四个字段，返回新行', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.post('http://localhost:3000/api/admin/destination', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            id: 9,
            name: '新目的地',
            coverImg: '/uploads/new.png',
            intro: '新简介',
            sort: 0,
            deleted: 0,
            createTime: '2026-10-03 09:00:00',
          },
        })
      }),
    )

    const created = await createAdminDestination({
      name: '新目的地',
      intro: '新简介',
      sort: 0,
      coverImg: '/uploads/new.png',
    })

    expect(bodies).toEqual([{ name: '新目的地', intro: '新简介', sort: 0, coverImg: '/uploads/new.png' }])
    expect(created.id).toBe(9)
    expect(created.name).toBe('新目的地')
    expect(created.sort).toBe(0)
  })

  it('PUT 编辑：方法 PUT、路径为 /admin/destination/{id}、body 为四个字段', async () => {
    const methods: string[] = []
    const bodies: unknown[] = []
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/destination/9', async ({ request }) => {
        methods.push(request.method)
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            id: 9,
            name: '改名目的地',
            coverImg: null,
            intro: '编辑后简介',
            sort: 5,
            deleted: 0,
            createTime: '2026-10-03 09:00:00',
          },
        })
      }),
    )

    const updated = await updateAdminDestination(9, {
      name: '改名目的地',
      intro: '编辑后简介',
      sort: 5,
      coverImg: null,
    })

    expect(methods).toEqual(['PUT'])
    expect(bodies).toEqual([{ name: '改名目的地', intro: '编辑后简介', sort: 5, coverImg: null }])
    expect(updated.name).toBe('改名目的地')
    expect(updated.coverImg).toBeNull()
  })

  it('DELETE 逻辑删：方法 DELETE、路径为 /admin/destination/{id}', async () => {
    const methods: string[] = []
    server.use(
      mockHttp.delete('http://localhost:3000/api/admin/destination/9', ({ request }) => {
        methods.push(request.method)
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await deleteAdminDestination(9)

    expect(methods).toEqual(['DELETE'])
  })
})

describe('后台目的地 api 错误分发', () => {
  it('400 删除保护透出后端业务错误 message', async () => {
    server.use(
      mockHttp.delete('http://localhost:3000/api/admin/destination/9', () =>
        HttpResponse.json(
          { code: 400, message: '该目的地仍有未删除的攻略，请先处理攻略后再删除', data: null },
          { status: 400 },
        ),
      ),
    )

    await expect(deleteAdminDestination(9)).rejects.toThrow('请先处理攻略')
  })

  it('400 同名判重透出后端业务错误 message', async () => {
    server.use(
      mockHttp.post('http://localhost:3000/api/admin/destination', () =>
        HttpResponse.json({ code: 400, message: '目的地名称已存在', data: null }, { status: 400 }),
      ),
    )

    await expect(
      createAdminDestination({ name: '三亚', intro: null, sort: 0, coverImg: null }),
    ).rejects.toThrow('目的地名称已存在')
  })

  it('403 非管理员访问透出无权限 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/destination/list', () =>
        HttpResponse.json({ code: 403, message: '无权限访问该资源', data: null }, { status: 403 }),
      ),
    )

    await expect(listAdminDestinations()).rejects.toThrow('无权限访问该资源')
  })
})
