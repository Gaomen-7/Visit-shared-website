import { http } from './http'
import type { PageResult } from './article'

/** 分页参数：三个 Tab 只接受 pageNum / pageSize（user_id 由后端从 Token 解析，前端不传作者参数）。 */
export interface RecordPageQuery {
  pageNum?: number
  pageSize?: number
}

/** 「我的收藏」条目：方案 §8.3 定案的五件字段。 */
export interface CollectRecord {
  articleId: number
  title: string
  coverImg: string | null
  authorNickname: string
  recordTime: string
}

/** 「我的点赞」条目：五件字段，与收藏同构。 */
export interface LikeRecord {
  articleId: number
  title: string
  coverImg: string | null
  authorNickname: string
  recordTime: string
}

/** 「评论记录」条目：方案 §8.3 定案的六件字段。 */
export interface CommentRecord {
  commentId: number
  articleId: number
  articleTitle: string
  articleCoverImg: string | null
  content: string
  commentTime: string
}

export async function pageMyCollects(query: RecordPageQuery): Promise<PageResult<CollectRecord>> {
  return (await http.get('/user/collect/page', { params: query })) as unknown as PageResult<CollectRecord>
}

export async function pageMyLikes(query: RecordPageQuery): Promise<PageResult<LikeRecord>> {
  return (await http.get('/user/like/page', { params: query })) as unknown as PageResult<LikeRecord>
}

export async function pageMyComments(query: RecordPageQuery): Promise<PageResult<CommentRecord>> {
  return (await http.get('/user/comment/page', { params: query })) as unknown as PageResult<CommentRecord>
}
