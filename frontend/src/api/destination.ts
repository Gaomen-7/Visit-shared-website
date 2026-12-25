import { http } from './http'
import type { ArticleCard, PageResult } from './types'

export interface DestinationOption {
  id: number
  name: string
}

export interface DestinationDetail {
  id: number
  name: string
  coverImg: string | null
  intro: string | null
}

/** 目的地选项列表（发布表单 / 筛选器），sort ASC, id ASC。 */
export async function listDestinationOptions(): Promise<DestinationOption[]> {
  return (await http.get('/destination/list')) as unknown as DestinationOption[]
}

export async function getDestinationDetail(id: number): Promise<DestinationDetail> {
  return (await http.get(`/destination/${id}`)) as unknown as DestinationDetail
}

export async function getDestinationArticles(
  id: number,
  params: { pageNum?: number; pageSize?: number; sort?: 'latest' | 'hot' },
): Promise<PageResult<ArticleCard>> {
  return (await http.get(`/destination/${id}/article/page`, { params })) as unknown as PageResult<ArticleCard>
}