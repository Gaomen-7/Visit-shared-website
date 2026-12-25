import axios, { type AxiosInstance } from 'axios'
import { ElMessage } from 'element-plus'
import type { Router } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const TOKEN_KEY = 'travel_share_token'

export interface ApiError extends Error {
  /** HTTP 状态码；网络异常时为 undefined。 */
  status?: number
  /** true 表示拦截器已统一弹出提示，页面无需重复 toast。 */
  handled?: boolean
}

export function createHttpClient(baseURL = '/api'): AxiosInstance {
  return axios.create({ baseURL, timeout: 15000 })
}

export const http = createHttpClient()

/** 页面 catch 里统一调用：拦截器已提示过的不再重复弹窗。 */
export function showError(e: unknown) {
  const err = e as ApiError | undefined
  if (!err?.handled) {
    ElMessage.error(err?.message || '操作失败')
  }
}

/**
 * 请求带 Authorization；响应解包统一信封；401 清态并带来源路由回登录页（GDD 0.2 / 0.3）；
 * 400 / 403 / 404 / 500 统一 toast 后端业务 message（拦截器提示后标记 handled，页面不重复提示）。
 */
export function installInterceptors(client: AxiosInstance, router: Router) {
  client.interceptors.request.use((config) => {
    const token = localStorage.getItem(TOKEN_KEY)
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  })

  client.interceptors.response.use(
    (response) => {
      const body = response.data as { code?: number; data?: unknown } | undefined
      if (body && typeof body.code === 'number') {
        return body.data
      }
      return response.data
    },
    (error) => {
      const status = error.response?.status as number | undefined
      const message =
        (error.response?.data as { message?: string } | undefined)?.message ??
        (status ? '请求失败，请稍后重试' : '网络异常，请稍后重试')
      const apiError: ApiError = Object.assign(new Error(message), { status })

      if (status === 401) {
        const auth = useAuthStore()
        auth.clear()
        const current = router.currentRoute.value
        if (current.path !== '/login') {
          router.replace({ path: '/login', query: { redirect: current.fullPath } })
        }
        apiError.handled = true
      } else {
        ElMessage.error(message)
        apiError.handled = true
      }

      return Promise.reject(apiError)
    },
  )
}