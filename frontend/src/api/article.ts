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
  /** 当前观察者是否已点赞；游客恒 false。 */
  liked: boolean
  /** 当前观察者是否已收藏；游客恒 false。 */
  collected: boolean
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

// ---------------------------------------------------------------- 写侧

export type ArticleAction = 'saveDraft' | 'submit'

/** 发布 / 编辑表单：双动作共用一份字段；expectedStatus 是打开表单时的状态快照。 */
export interface ArticleFormPayload {
  title?: string | null
  destinationId?: number | null
  tagIds?: number[] | null
  coverImg?: string | null
  content?: string | null
  days?: number | null
  cost?: number | null
  action: ArticleAction
  expectedStatus?: number | null
}

export interface ArticleSaveResult {
  id: number
  status: number
}

export async function createArticle(payload: ArticleFormPayload): Promise<ArticleSaveResult> {
  return (await http.post('/article', payload)) as unknown as ArticleSaveResult
}

export async function updateArticle(
  id: number,
  payload: ArticleFormPayload,
): Promise<ArticleSaveResult> {
  return (await http.put(`/article/${id}`, payload)) as unknown as ArticleSaveResult
}

export async function deleteArticle(id: number): Promise<void> {
  await http.delete(`/article/${id}`)
}

// ------------------------------------------------------------ 我的发布

export interface MyArticleCard {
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
}

export interface ManageQuery {
  pageNum?: number
  pageSize?: number
  status?: number
}

export async function pageMyArticles(query: ManageQuery): Promise<PageResult<MyArticleCard>> {
  return (await http.get('/user/article/page', { params: query })) as unknown as PageResult<MyArticleCard>
}

// ------------------------------------------------------------ 后台审核

export interface AdminArticleCard {
  id: number
  title: string
  coverImg: string | null
  authorId: number
  authorNickname: string
  destinationName: string | null
  status: number
  rejectReason: string | null
  days: number | null
  cost: number | null
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  createTime: string
  updateTime: string
}

export type AuditAction = 'approve' | 'reject' | 'off' | 'restore'

export interface AuditPayload {
  id: number
  action: AuditAction
  reason?: string | null
  expectedStatus?: number | null
}

export async function pageAdminArticles(query: ManageQuery): Promise<PageResult<AdminArticleCard>> {
  return (await http.get('/admin/article/page', { params: query })) as unknown as PageResult<AdminArticleCard>
}

export async function getAdminArticle(id: number): Promise<ArticleDetail> {
  return (await http.get(`/admin/article/${id}`)) as unknown as ArticleDetail
}

export async function auditArticle(payload: AuditPayload): Promise<void> {
  await http.put('/admin/article/audit', payload)
}
