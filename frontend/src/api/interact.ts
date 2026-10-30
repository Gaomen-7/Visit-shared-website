import { http } from './http'

/** 点赞写端点响应 data：只回最新 likeCount，前端就地刷新。 */
export interface LikeCountResult {
  likeCount: number
}

/** 收藏写端点响应 data：只回最新 collectCount。 */
export interface CollectCountResult {
  collectCount: number
}

export async function likeArticle(articleId: number): Promise<LikeCountResult> {
  return (await http.post(`/like/${articleId}`)) as unknown as LikeCountResult
}

export async function unlikeArticle(articleId: number): Promise<LikeCountResult> {
  return (await http.delete(`/like/${articleId}`)) as unknown as LikeCountResult
}

export async function collectArticle(articleId: number): Promise<CollectCountResult> {
  return (await http.post(`/collect/${articleId}`)) as unknown as CollectCountResult
}

export async function uncollectArticle(articleId: number): Promise<CollectCountResult> {
  return (await http.delete(`/collect/${articleId}`)) as unknown as CollectCountResult
}
