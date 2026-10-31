import { http } from './http'

/** 跳转目标类型：只允许前台可执行的攻略详情或目的地聚合页，不做自由文本外链。 */
export type CarouselTargetType = 'ARTICLE' | 'DESTINATION'

/** 后台轮播全量行：后台全集原则下列表含停用与已逻辑删除的行（status / deleted 带标注）。 */
export interface AdminCarousel {
  id: number
  imgUrl: string | null
  targetType: CarouselTargetType
  targetId: number
  /** 解析后的跳转目标名称（攻略标题 / 目的地名称）。 */
  targetName: string | null
  sort: number
  /** 1 启用 / 0 停用。 */
  status: number
  /** 1 = 已逻辑删（后台全集带标注供溯源）。 */
  deleted: number
  createTime: string
  updateTime: string
}

/** 新增 / 编辑轮播的请求体：图片可空，目标为类型 + 对象主键，排序值与启用状态。 */
export interface CarouselPayload {
  imgUrl: string | null
  targetType: CarouselTargetType
  targetId: number
  sort: number
  status: number
}

/** 轮播全量列表（含停用与已删标注，不分页，按 sort 升序）。 */
export async function listAdminCarousels(): Promise<AdminCarousel[]> {
  return (await http.get('/admin/carousel/list')) as unknown as AdminCarousel[]
}

/** 新增轮播：目标须存在且未逻辑删，否则返回业务错误；图片可留空走占位图。 */
export async function createAdminCarousel(payload: CarouselPayload): Promise<AdminCarousel> {
  return (await http.post('/admin/carousel', payload)) as unknown as AdminCarousel
}

/** 编辑轮播：整体覆盖图片 / 目标 / 排序 / 启用状态。 */
export async function updateAdminCarousel(
  id: number,
  payload: CarouselPayload,
): Promise<AdminCarousel> {
  return (await http.put(`/admin/carousel/${id}`, payload)) as unknown as AdminCarousel
}

/** 逻辑删：行留库供溯源，前台启用项随之消失。 */
export async function deleteAdminCarousel(id: number): Promise<void> {
  await http.delete(`/admin/carousel/${id}`)
}
