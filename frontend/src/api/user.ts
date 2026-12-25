import { http } from './http'
import type { ArticleTag, PageResult } from './types'

export interface UserArticleItem {
  id: number
  title: string
  coverImg: string | null
  status: number
  rejectReason: string | null
  updateTime: string
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  destinationId: number | null
  destinationName: string | null
  tags: ArticleTag[]
}

/** 我的点赞 / 我的收藏同构行。 */
export interface UserRecordItem {
  articleId: number
  title: string
  coverImg: string | null
  authorNickname: string | null
  recordTime: string
}

export interface UserCommentItem {
  commentId: number
  articleId: number
  articleTitle: string | null
  articleCoverImg: string | null
  content: string
  commentTime: string
}

/** 我的发布（五态全量，update_time DESC, id DESC）。 */
export async function pageMyArticles(params: {
  pageNum?: number
  pageSize?: number
  status?: number
}): Promise<PageResult<UserArticleItem>> {
  return (await http.get('/user/article/page', { params })) as unknown as PageResult<UserArticleItem>
}

export async function pageMyLikes(params: {
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<UserRecordItem>> {
  return (await http.get('/user/like/page', { params })) as unknown as PageResult<UserRecordItem>
}

export async function pageMyCollects(params: {
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<UserRecordItem>> {
  return (await http.get('/user/collect/page', { params })) as unknown as PageResult<UserRecordItem>
}

export async function pageMyComments(params: {
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<UserCommentItem>> {
  return (await http.get('/user/comment/page', { params })) as unknown as PageResult<UserCommentItem>
}