import { http } from './http'

/** 后台目的地全量行：后台全集原则下列表含已逻辑删除的目的地（deleted=1 带标注）。 */
export interface AdminDestination {
  id: number
  name: string
  coverImg: string | null
  intro: string | null
  sort: number
  /** 1 = 已逻辑删（后台全集带标注供溯源）。 */
  deleted: number
  createTime: string
}

/** 新增 / 编辑目的地的请求体：名称、简介、排序值、封面图（上传接口返回的相对 URL）。 */
export interface DestinationPayload {
  name: string
  intro: string | null
  sort: number
  coverImg: string | null
}

/** 目的地全量列表（含已删标注，不分页）。 */
export async function listAdminDestinations(): Promise<AdminDestination[]> {
  return (await http.get('/admin/destination/list')) as unknown as AdminDestination[]
}

/** 新增目的地：未删除范围同名判重，同名返回业务错误；新增后立即出现在前台入口与发布表单选项里。 */
export async function createAdminDestination(payload: DestinationPayload): Promise<AdminDestination> {
  return (await http.post('/admin/destination', payload)) as unknown as AdminDestination
}

/** 编辑目的地：与未删同名目的地冲突返回业务错误。 */
export async function updateAdminDestination(
  id: number,
  payload: DestinationPayload,
): Promise<AdminDestination> {
  return (await http.put(`/admin/destination/${id}`, payload)) as unknown as AdminDestination
}

/** 逻辑删：仍有未删除攻略时后端 400 删除保护；成功后从前台一切入口消失。 */
export async function deleteAdminDestination(id: number): Promise<void> {
  await http.delete(`/admin/destination/${id}`)
}
