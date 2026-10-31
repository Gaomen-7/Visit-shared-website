import { http } from './http'
import type { PageResult } from './article'

export type UserRole = 'USER' | 'ADMIN'

/** 后台用户巡查行：账号治理所需的五个字段（另带 id 供动作定位）。 */
export interface AdminUserCard {
  id: number
  username: string
  nickname: string
  role: UserRole
  status: number
  createTime: string
}

export interface AdminUserQuery {
  pageNum?: number
  pageSize?: number
  keyword?: string
  role?: UserRole
  status?: 0 | 1
}

export async function pageAdminUsers(query: AdminUserQuery): Promise<PageResult<AdminUserCard>> {
  return (await http.get('/admin/user/page', {
    params: query,
  })) as unknown as PageResult<AdminUserCard>
}

/** 禁用（status=0）/ 启用（status=1）。禁用后登录被拒，在途 token 不立即失效。 */
export async function changeUserStatus(id: number, status: 0 | 1): Promise<void> {
  await http.put('/admin/user/status', { id, status })
}

/** 重置密码：结果恒为固定默认密码 123456，后端把该值带回供反馈明示。 */
export async function resetUserPassword(id: number): Promise<{ password: string }> {
  return (await http.put('/admin/user/password/reset', { id })) as unknown as {
    password: string
  }
}

/** 角色分配：USER / ADMIN 两值，管理员仅经此产生。 */
export async function changeUserRole(id: number, role: UserRole): Promise<void> {
  await http.put('/admin/user/role', { id, role })
}
