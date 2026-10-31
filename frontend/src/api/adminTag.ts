import { http } from './http'

/** 后台标签全量行：后台全集原则下列表含已逻辑删除的标签（deleted=1 带标注）。 */
export interface AdminTag {
  id: number
  name: string
  /** 1 = 已逻辑删（后台全集带标注供溯源）。 */
  deleted: number
  createTime: string
}

/** 标签全量列表（含已删标注，不分页——选项型小数据集）。 */
export async function listAdminTags(): Promise<AdminTag[]> {
  return (await http.get('/admin/tag/list')) as unknown as AdminTag[]
}

/** 新增标签：未删除范围同名判重，同名返回业务错误；新增后立即出现在发布表单的标签选项里。 */
export async function createAdminTag(name: string): Promise<AdminTag> {
  return (await http.post('/admin/tag', { name })) as unknown as AdminTag
}

/** 改名：前台攻略详情与发布表单选项同步更新；与未删同名标签冲突返回业务错误。 */
export async function renameAdminTag(id: number, name: string): Promise<AdminTag> {
  return (await http.put(`/admin/tag/${id}`, { name })) as unknown as AdminTag
}

/** 逻辑删：从前台选项与详情展示消失，历史关联行留库；已删标签再删返回业务错误。 */
export async function deleteAdminTag(id: number): Promise<void> {
  await http.delete(`/admin/tag/${id}`)
}
