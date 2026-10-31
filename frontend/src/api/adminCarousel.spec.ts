import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import {
  createAdminCarousel,
  deleteAdminCarousel,
  listAdminCarousels,
  updateAdminCarousel,
} from './adminCarousel'

const Blank = defineComponent({ render: () => null })

const articleRow = {
  id: 1,
  imgUrl: null,
  targetType: 'ARTICLE',
  targetId: 1,
  targetName: '三亚五日自由行',
  sort: 1,
  status: 1,
  deleted: 0,
  createTime: '2026-10-01 09:00:00',
  updateTime: '2026-10-01 09:00:00',
}
const deletedRow = {
  id: 9,
  imgUrl: '/uploads/old.png',
  targetType: 'DESTINATION',
  targetId: 8,
  targetName: '下线目的地',
  sort: 99,
  status: 0,
  deleted: 1,
  createTime: '2026-10-02 09:00:00',
  updateTime: '2026-10-02 09:00:00',
}

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/carousel/list', () =>
    HttpResponse.json({ code: 200, message: 'success', data: [articleRow, deletedRow] }),
  ),
  mockHttp.post('http://localhost:3000/api/admin/carousel', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        id: 10,
        imgUrl: '/uploads/new.png',
        targetType: 'DESTINATION',
        targetId: 2,
        targetName: '青岛',
        sort: 5,
        status: 1,
        deleted: 0,
        createTime: '2026-10-03 09:00:00',
        updateTime: '2026-10-03 09:00:00',
      },
    }),
  ),
  mockHttp.put('http://localhost:3000/api/admin/carousel/10', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        id: 10,
        imgUrl: null,
        targetType: 'ARTICLE',
        targetId: 2,
        targetName: '青岛老城区漫步',
        sort: 7,
        status: 0,
        deleted: 0,
        createTime: '2026-10-03 09:00:00',
        updateTime: '2026-10-03 09:00:00',
      },
    }),
  ),
  mockHttp.delete('http://localhost:3000/api/admin/carousel/10', () =>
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

describe('后台轮播 api 请求形态', () => {
  it('GET 全量列表：路径为 /admin/carousel/list，解包后含停用与已删标注', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/carousel/list', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({ code: 200, message: 'success', data: [articleRow, deletedRow] })
      }),
    )

    const data = await listAdminCarousels()

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/carousel/list')
    expect(data).toHaveLength(2)
    expect(data[0].targetName).toBe('三亚五日自由行')
    expect(data[1].status).toBe(0)
    expect(data[1].deleted).toBe(1)
  })

  it('POST 新增：路径为 /admin/carousel，body 为五个字段，返回解析后的目标名称', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.post('http://localhost:3000/api/admin/carousel', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            id: 10,
            imgUrl: '/uploads/new.png',
            targetType: 'DESTINATION',
            targetId: 2,
            targetName: '青岛',
            sort: 5,
            status: 1,
            deleted: 0,
            createTime: '2026-10-03 09:00:00',
            updateTime: '2026-10-03 09:00:00',
          },
        })
      }),
    )

    const created = await createAdminCarousel({
      imgUrl: '/uploads/new.png',
      targetType: 'DESTINATION',
      targetId: 2,
      sort: 5,
      status: 1,
    })

    expect(bodies).toEqual([
      { imgUrl: '/uploads/new.png', targetType: 'DESTINATION', targetId: 2, sort: 5, status: 1 },
    ])
    expect(created.id).toBe(10)
    expect(created.targetName).toBe('青岛')
    expect(created.targetType).toBe('DESTINATION')
  })

  it('PUT 编辑：方法 PUT、路径为 /admin/carousel/{id}、body 为五个字段', async () => {
    const methods: string[] = []
    const bodies: unknown[] = []
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/carousel/10', async ({ request }) => {
        methods.push(request.method)
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            id: 10,
            imgUrl: null,
            targetType: 'ARTICLE',
            targetId: 2,
            targetName: '青岛老城区漫步',
            sort: 7,
            status: 0,
            deleted: 0,
            createTime: '2026-10-03 09:00:00',
            updateTime: '2026-10-03 09:00:00',
          },
        })
      }),
    )

    const updated = await updateAdminCarousel(10, {
      imgUrl: null,
      targetType: 'ARTICLE',
      targetId: 2,
      sort: 7,
      status: 0,
    })

    expect(methods).toEqual(['PUT'])
    expect(bodies).toEqual([{ imgUrl: null, targetType: 'ARTICLE', targetId: 2, sort: 7, status: 0 }])
    expect(updated.sort).toBe(7)
    expect(updated.status).toBe(0)
    expect(updated.imgUrl).toBeNull()
  })

  it('DELETE 逻辑删：方法 DELETE、路径为 /admin/carousel/{id}', async () => {
    const methods: string[] = []
    server.use(
      mockHttp.delete('http://localhost:3000/api/admin/carousel/10', ({ request }) => {
        methods.push(request.method)
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await deleteAdminCarousel(10)

    expect(methods).toEqual(['DELETE'])
  })
})

describe('后台轮播 api 错误分发', () => {
  it('400 目标校验失败透出后端业务错误 message', async () => {
    server.use(
      mockHttp.post('http://localhost:3000/api/admin/carousel', () =>
        HttpResponse.json(
          { code: 400, message: '跳转目标不存在或已删除', data: null },
          { status: 400 },
        ),
      ),
    )

    await expect(
      createAdminCarousel({ imgUrl: null, targetType: 'ARTICLE', targetId: 999, sort: 0, status: 1 }),
    ).rejects.toThrow('跳转目标不存在或已删除')
  })

  it('403 非管理员访问透出无权限 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/carousel/list', () =>
        HttpResponse.json({ code: 403, message: '无权限访问该资源', data: null }, { status: 403 }),
      ),
    )

    await expect(listAdminCarousels()).rejects.toThrow('无权限访问该资源')
  })
})
