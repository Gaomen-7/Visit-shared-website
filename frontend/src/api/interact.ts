import { http } from './http'
import type { CollectState, LikeState } from './types'

export async function likeArticle(articleId: number): Promise<LikeState> {
  return (await http.post(`/like/${articleId}`)) as unknown as LikeState
}

export async function cancelLikeArticle(articleId: number): Promise<LikeState> {
  return (await http.delete(`/like/${articleId}`)) as unknown as LikeState
}

export async function collectArticle(articleId: number): Promise<CollectState> {
  return (await http.post(`/collect/${articleId}`)) as unknown as CollectState
}

export async function cancelCollectArticle(articleId: number): Promise<CollectState> {
  return (await http.delete(`/collect/${articleId}`)) as unknown as CollectState
}