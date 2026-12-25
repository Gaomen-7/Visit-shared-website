import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { setupServer } from 'msw/node'
import { http as mockHttp, HttpResponse } from 'msw'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent } from 'vue'
import { ElMessage } from 'element-plus'
import { createHttpClient, installInterceptors, showError } from './http'
import { useAuthStore } from '@/stores/auth'

const Blank = defineComponent({ render: () => null })

// 网络层打桩（MSW），不 mock 组件或业务模块内部。
const server = setupServer(
  mockHttp.get('http://localhost:3000/api/user/profile', () =>
    HttpResponse.json({ code: 401, message: '未登录或登录状态已失效', data: null }, { status: 401 }),
  ),
  mockHttp.get('http://localhost:3000/api/bad-request', () =>
    HttpResponse.json({ code: 400, message: '标题长度需为 1-50 个字符', data: null }, { status: 400 }),
  ),
  mockHttp.get('http://localhost:3000/api/forbidden', () =>
    HttpResponse.json({ code: 403, message: '无权限执行该操作', data: null }, { status: 403 }),
  ),
  mockHttp.get('http://localhost:3000/api/disabled', () =>
    HttpResponse.json({ code: 401, message: '账号已被禁用，请重新登录', data: null }, { status: 401 }),
  ),
)

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }))
afterEach(() => {
  server.resetHandlers()
  vi.restoreAllMocks()
})
afterAll(() => server.close())

async function makeClient() {
  setActivePinia(createPinia())
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: Blank },
      { path: '/user/profile', component: Blank },
      { path: '/login', component: Blank },
    ],
  })
  await router.push('/user/profile')
  const client = createHttpClient('http://localhost:3000/api')
  installInterceptors(client, router)
  return { client, router }
}

describe('响应 401', () => {
  it('清空登录态并跳登录页，redirect 为当前路径', async () => {
    setActivePinia(createPinia())
    localStorage.setItem('travel_share_token', 'fake-token')
    localStorage.setItem(
      'travel_share_user',
      JSON.stringify({ userId: 1, username: 'someone', nickname: 'someone', avatar: null, role: 'USER' }),
    )

    const auth = useAuthStore()
    expect(auth.token).toBe('fake-token')

    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: Blank },
        { path: '/user/profile', component: Blank },
        { path: '/login', component: Blank },
      ],
    })
    await router.push('/user/profile')

    const client = createHttpClient('http://localhost:3000/api')
    installInterceptors(client, router)

    await expect(client.get('/user/profile')).rejects.toThrow()

    expect(auth.token).toBe('')
    expect(localStorage.getItem('travel_share_token')).toBeNull()
    await vi.waitFor(() => {
      expect(router.currentRoute.value.path).toBe('/login')
    })
    expect(router.currentRoute.value.query.redirect).toBe('/user/profile')
  })
})

describe('响应 401 账号被禁用', () => {
  it('弹出后端禁用提示并清登录态跳登录页', async () => {
    localStorage.setItem('travel_share_token', 'fake-token')
    localStorage.setItem(
      'travel_share_user',
      JSON.stringify({ userId: 3, username: 'muzi', nickname: '木子', avatar: null, role: 'USER' }),
    )
    const toast = vi.spyOn(ElMessage, 'error').mockImplementation((() => undefined) as never)
    const { client, router } = await makeClient()
    const auth = useAuthStore()

    const err = await client.get('/disabled').catch((e) => e)

    expect(err.status).toBe(401)
    expect(err.message).toBe('账号已被禁用，请重新登录')
    expect(err.handled).toBe(true)
    expect(toast).toHaveBeenCalledTimes(1)
    expect(toast).toHaveBeenCalledWith('账号已被禁用，请重新登录')
    expect(auth.token).toBe('')
    expect(localStorage.getItem('travel_share_token')).toBeNull()
    await vi.waitFor(() => {
      expect(router.currentRoute.value.path).toBe('/login')
    })
    expect(router.currentRoute.value.query.redirect).toBe('/user/profile')
  })
})

describe('响应 400 / 403', () => {
  it('400 统一弹出后端业务 message、标记 handled 且不跳转登录页', async () => {
    const toast = vi.spyOn(ElMessage, 'error').mockImplementation((() => undefined) as never)
    const { client, router } = await makeClient()

    const err = await client.get('/bad-request').catch((e) => e)

    expect(err.message).toBe('标题长度需为 1-50 个字符')
    expect(err.status).toBe(400)
    expect(err.handled).toBe(true)
    expect(toast).toHaveBeenCalledTimes(1)
    expect(toast).toHaveBeenCalledWith('标题长度需为 1-50 个字符')

    // 页面 catch 里再调用 showError 不应重复弹窗
    showError(err)
    expect(toast).toHaveBeenCalledTimes(1)
    expect(router.currentRoute.value.path).toBe('/user/profile')
  })

  it('403 弹出后端无权限 message 且不清理登录态', async () => {
    localStorage.setItem('travel_share_token', 'fake-token')
    localStorage.setItem(
      'travel_share_user',
      JSON.stringify({ userId: 2, username: 'xiaohai', nickname: '小海', avatar: null, role: 'USER' }),
    )
    const toast = vi.spyOn(ElMessage, 'error').mockImplementation((() => undefined) as never)
    const { client } = await makeClient()
    const auth = useAuthStore()

    const err = await client.get('/forbidden').catch((e) => e)

    expect(err.status).toBe(403)
    expect(err.message).toBe('无权限执行该操作')
    expect(err.handled).toBe(true)
    expect(toast).toHaveBeenCalledWith('无权限执行该操作')
    expect(auth.token).toBe('fake-token')
  })
})