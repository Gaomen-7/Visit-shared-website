import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { http as apiHttp, installInterceptors } from './http'
import {
  changeUserRole,
  changeUserStatus,
  pageAdminUsers,
  resetUserPassword,
} from './adminUser'

const Blank = defineComponent({ render: () => null })

const server = setupServer(
  mockHttp.get('http://localhost:3000/api/admin/user/page', () =>
    HttpResponse.json({
      code: 200,
      message: 'success',
      data: {
        records: [
          {
            id: 7,
            username: 'traveler_xiaohai',
            nickname: '小海',
            role: 'USER',
            status: 1,
            createTime: '2026-10-01 09:00:00',
          },
        ],
        total: 1,
        pages: 1,
      },
    }),
  ),
  mockHttp.put('http://localhost:3000/api/admin/user/status', () =>
    HttpResponse.json({ code: 200, message: 'success', data: null }),
  ),
  mockHttp.put('http://localhost:3000/api/admin/user/role', () =>
    HttpResponse.json({ code: 200, message: 'success', data: null }),
  ),
  mockHttp.put('http://localhost:3000/api/admin/user/password/reset', () =>
    HttpResponse.json({ code: 200, message: 'success', data: { password: '123456' } }),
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

describe('后台用户 api 请求形态', () => {
  it('GET 分页：路径为 /admin/user/page，查询参数带 pageNum / pageSize / keyword / role / status', async () => {
    const seen: URL[] = []
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/user/page', ({ request }) => {
        seen.push(new URL(request.url))
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: {
            records: [
              {
                id: 7,
                username: 'traveler_xiaohai',
                nickname: '小海',
                role: 'USER',
                status: 1,
                createTime: '2026-10-01 09:00:00',
              },
            ],
            total: 1,
            pages: 1,
          },
        })
      }),
    )

    const data = await pageAdminUsers({
      pageNum: 2,
      pageSize: 10,
      keyword: '小海',
      role: 'USER',
      status: 1,
    })

    expect(seen).toHaveLength(1)
    expect(seen[0].pathname).toBe('/api/admin/user/page')
    expect(seen[0].searchParams.get('pageNum')).toBe('2')
    expect(seen[0].searchParams.get('pageSize')).toBe('10')
    expect(seen[0].searchParams.get('keyword')).toBe('小海')
    expect(seen[0].searchParams.get('role')).toBe('USER')
    expect(seen[0].searchParams.get('status')).toBe('1')
    expect(data.records[0].username).toBe('traveler_xiaohai')
    expect(data.records[0].createTime).toBe('2026-10-01 09:00:00')
    expect(data.total).toBe(1)
    expect(data.pages).toBe(1)
  })

  it('PUT 状态切换：body 为 {id, status}', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/user/status', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await changeUserStatus(7, 0)

    expect(bodies).toEqual([{ id: 7, status: 0 }])
  })

  it('PUT 角色分配：body 为 {id, role}', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/user/role', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({ code: 200, message: 'success', data: null })
      }),
    )

    await changeUserRole(7, 'ADMIN')

    expect(bodies).toEqual([{ id: 7, role: 'ADMIN' }])
  })

  it('PUT 重置密码：body 为 {id}，返回固定默认密码 123456', async () => {
    const bodies: unknown[] = []
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/user/password/reset', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json({
          code: 200,
          message: 'success',
          data: { password: '123456' },
        })
      }),
    )

    const result = await resetUserPassword(7)

    expect(bodies).toEqual([{ id: 7 }])
    expect(result.password).toBe('123456')
  })
})

describe('后台用户 api 错误分发', () => {
  it('400 自保护拒绝透出后端 message', async () => {
    server.use(
      mockHttp.put('http://localhost:3000/api/admin/user/password/reset', () =>
        HttpResponse.json(
          { code: 400, message: '请前往个人中心修改自己的密码', data: null },
          { status: 400 },
        ),
      ),
    )

    await expect(resetUserPassword(1)).rejects.toThrow('请前往个人中心修改自己的密码')
  })

  it('403 非管理员访问透出无权限 message', async () => {
    server.use(
      mockHttp.get('http://localhost:3000/api/admin/user/page', () =>
        HttpResponse.json(
          { code: 403, message: '无权限访问该资源', data: null },
          { status: 403 },
        ),
      ),
    )

    await expect(pageAdminUsers({ pageNum: 1, pageSize: 10 })).rejects.toThrow('无权限访问该资源')
  })
})
