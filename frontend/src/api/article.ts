import { http } from './http'
import type { ArticleDetail, ArticleListItem, ArticleSavePayload, ArticleWriteResult, PageResult } from './types'

export interface ArticlePageQuery {
  pageNum?: number
  pageSize?: number
  sort?: 'latest' | 'hot'
  keyword?: string
  destinationId?: number
  tagId?: number
  minCost?: number
  maxCost?: number
}

/** 攻略列表（仅前台可见：status=2 且 deleted=0）。 */
export async function pageArticles(params: ArticlePageQuery): Promise<PageResult<ArticleListItem>> {
  return (await http.get('/article/page', { params })) as unknown as PageResult<ArticleListItem>
}

/** 攻略详情：通过态浏览量 +1；作者本人可预览非通过态（不计浏览量）；其余 404。 */
export async function getArticleDetail(id: number): Promise<ArticleDetail> {
  return (await http.get(`/article/${id}`)) as unknown as ArticleDetail
}

/** 作者编辑态专属详情（P1-1）：仅本人五态可读，严格只读、不自增浏览量。 */
export async function getMyArticleDetail(id: number): Promise<ArticleDetail> {
  return (await http.get(`/article/mine/${id}`)) as unknown as ArticleDetail
}

export async function createArticle(payload: ArticleSavePayload): Promise<ArticleWriteResult> {
  return (await http.post('/article', payload)) as unknown as ArticleWriteResult
}

export async function updateArticle(id: number, payload: ArticleSavePayload): Promise<ArticleWriteResult> {
  return (await http.put(`/article/${id}`, payload)) as unknown as ArticleWriteResult
}

/** 快捷提交审核：对库内现有数据做提交档校验并迁移待审。 */
export async function quickSubmitArticle(id: number): Promise<ArticleWriteResult> {
  return (await http.put(`/article/${id}/submit`)) as unknown as ArticleWriteResult
}

export async function deleteArticle(id: number): Promise<void> {
  await http.delete(`/article/${id}`)
}