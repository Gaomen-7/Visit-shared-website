import { http } from './http'
import type { ArticleCard, ArticleQuery, PageResult } from './article'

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

export async function listDestinations(): Promise<DestinationOption[]> {
  return (await http.get('/destination/list')) as unknown as DestinationOption[]
}

export async function getDestination(id: number): Promise<DestinationDetail> {
  return (await http.get(`/destination/${id}`)) as unknown as DestinationDetail
}

/** 聚合页主体查询参数：只保留列表读路径的排序与分页三元组，其余筛选不属于聚合页。 */
export type DestinationArticleQuery = Pick<ArticleQuery, 'pageNum' | 'pageSize' | 'sort'>

/** 该目的地下的前台可见攻略分页（公开档）：卡片形态与攻略列表同一份 VO。 */
export async function pageDestinationArticles(
  id: number,
  query: DestinationArticleQuery,
): Promise<PageResult<ArticleCard>> {
  return (await http.get(`/destination/${id}/article/page`, {
    params: query,
  })) as unknown as PageResult<ArticleCard>
}
