import { http } from './http'

export interface ArticleCard {
  id: number
  title: string
  coverImg: string | null
  authorNickname: string
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  days: number | null
  cost: number | null
  createTime: string
}

export interface ArticleTag {
  id: number
  name: string
}

export interface ArticleDetail {
  id: number
  title: string
  content: string
  coverImg: string | null
  authorId: number
  authorNickname: string | null
  authorAvatar: string | null
  destinationId: number | null
  destinationName: string | null
  tags: ArticleTag[]
  days: number | null
  cost: number | null
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  status: number
  rejectReason: string | null
  preview: boolean
  createTime: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  pages: number
}

export type ArticleSort = 'latest' | 'hot'

export interface ArticleQuery {
  pageNum?: number
  pageSize?: number
  sort?: ArticleSort
  keyword?: string
  destinationId?: number
  tagId?: number
  costMin?: number
  costMax?: number
}

export async function pageArticles(query: ArticleQuery): Promise<PageResult<ArticleCard>> {
  return (await http.get('/article/page', { params: query })) as unknown as PageResult<ArticleCard>
}

export async function getArticle(id: number): Promise<ArticleDetail> {
  return (await http.get(`/article/${id}`)) as unknown as ArticleDetail
}
