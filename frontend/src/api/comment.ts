import { http } from './http'
import type { PageResult } from './article'

/**
 * 一级评论条目（GET /api/comment 的 records 元素）。
 * mine 是视角标记：有效 Token 时比对评论作者，游客视角恒 false。
 */
export interface CommentItem {
  id: number
  content: string
  authorNickname: string | null
  authorAvatar: string | null
  createTime: string
  mine: boolean
}

export interface CommentPageQuery {
  articleId: number
  pageNum?: number
  pageSize?: number
}

/** 评论列表：读公开档，游客亦可请求；正序（旧到新）。 */
export async function pageComments(query: CommentPageQuery): Promise<PageResult<CommentItem>> {
  return (await http.get('/comment', { params: query })) as unknown as PageResult<CommentItem>
}

export interface CommentCreatePayload {
  articleId: number
  content: string
}

/** 发表评论：写登录档，响应 data 为刚发表的一条（mine = true）。 */
export async function createComment(payload: CommentCreatePayload): Promise<CommentItem> {
  return (await http.post('/comment', payload)) as unknown as CommentItem
}

/** 作者自删评论：仅本人可删，逻辑删除且评论数 −1。 */
export async function deleteComment(id: number): Promise<void> {
  await http.delete(`/comment/${id}`)
}
