import { http } from './http'
import type { ArticleTag } from './types'

export interface TagOption extends ArticleTag {}

/** 前台标签选项（筛选器 / 发布表单），id ASC。 */
export async function listTagOptions(): Promise<TagOption[]> {
  const data = (await http.get('/tag/list')) as unknown as ArticleTag[]
  return data.map((t) => ({ id: t.id, name: t.name }))
}