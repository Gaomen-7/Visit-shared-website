import { http } from './http'
import type { CommentItem, PageResult } from './types'

/** 一级评论公开分页（create_time 正序）。 */
export async function pageComments(
  articleId: number,
  params: { pageNum?: number; pageSize?: number },
): Promise<PageResult<CommentItem>> {
  return (await http.get('/comment', { params: { articleId, ...params } })) as unknown as PageResult<CommentItem>
}

export async function createComment(articleId: number, content: string): Promise<CommentItem> {
  return (await http.post('/comment', { articleId, content })) as unknown as CommentItem
}

export async function deleteComment(id: number): Promise<void> {
  await http.delete(`/comment/${id}`)
}