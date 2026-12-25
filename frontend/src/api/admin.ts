import { http } from './http'
import type { ArticleDetail, ArticleTag, PageResult } from './types'

// ---------- 数据看板 ----------

export interface AdminHotArticle {
  id: number
  title: string
  coverImg: string | null
  authorNickname: string | null
  viewCount: number
  likeCount: number
  collectCount: number
}

export interface AdminStatsOverview {
  userCount: number
  articleCount: number
  todayUserCount: number
  todayArticleCount: number
  hotArticles: AdminHotArticle[]
}

export async function getStatsOverview(): Promise<AdminStatsOverview> {
  return (await http.get('/admin/stats/overview')) as unknown as AdminStatsOverview
}

export interface AdminTrendPoint {
  date: string
  userCount: number
  articleCount: number
}

export interface AdminStatusCount {
  status: number
  label: string
  count: number
}

export interface AdminRankItem {
  id: number
  name: string
  articleCount: number
}

export interface AdminStatsCharts {
  trend: AdminTrendPoint[]
  articleStatusDistribution: AdminStatusCount[]
  destinationRank: AdminRankItem[]
  tagRank: AdminRankItem[]
}

export async function getStatsCharts(days: 7 | 30): Promise<AdminStatsCharts> {
  return (await http.get('/admin/stats/charts', { params: { days } })) as unknown as AdminStatsCharts
}

// ---------- 攻略审核 ----------

export interface AdminArticleItem {
  id: number
  title: string
  coverImg: string | null
  authorId: number
  authorNickname: string | null
  destinationId: number | null
  destinationName: string | null
  tags: ArticleTag[]
  status: number
  rejectReason: string | null
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  createTime: string
  updateTime: string
}

export async function pageAdminArticles(params: {
  pageNum?: number
  pageSize?: number
  status?: number
  keyword?: string
  destinationId?: number
}): Promise<PageResult<AdminArticleItem>> {
  return (await http.get('/admin/article/page', { params })) as unknown as PageResult<AdminArticleItem>
}

/** 后台详情：任意未删状态可见，不累加浏览量。 */
export async function getAdminArticleDetail(id: number): Promise<ArticleDetail> {
  return (await http.get(`/admin/article/${id}`)) as unknown as ArticleDetail
}

export async function auditArticle(articleId: number, action: 'APPROVE' | 'REJECT', rejectReason?: string) {
  await http.put('/admin/article/audit', { articleId, action, rejectReason })
}

export async function offShelfArticle(id: number, rejectReason: string) {
  await http.put(`/admin/article/${id}/off-shelf`, { rejectReason })
}

export async function restoreArticle(id: number) {
  await http.put(`/admin/article/${id}/restore`)
}

// ---------- 目的地管理 ----------

export interface AdminDestination {
  id: number
  name: string
  coverImg: string | null
  intro: string | null
  sort: number
  createTime: string
  updateTime: string
}

export interface DestinationSavePayload {
  name: string
  coverImg: string | null
  intro: string | null
  sort: number | null
}

export async function pageAdminDestinations(params: {
  pageNum?: number
  pageSize?: number
  keyword?: string
}): Promise<PageResult<AdminDestination>> {
  return (await http.get('/admin/destination/page', { params })) as unknown as PageResult<AdminDestination>
}

export async function createDestination(payload: DestinationSavePayload): Promise<AdminDestination> {
  return (await http.post('/admin/destination', payload)) as unknown as AdminDestination
}

export async function updateDestination(id: number, payload: DestinationSavePayload): Promise<AdminDestination> {
  return (await http.put(`/admin/destination/${id}`, payload)) as unknown as AdminDestination
}

export async function deleteDestination(id: number): Promise<void> {
  await http.delete(`/admin/destination/${id}`)
}

// ---------- 标签管理 ----------

export interface AdminTag {
  id: number
  name: string
  createTime: string
  updateTime: string
}

export async function pageAdminTags(params: {
  pageNum?: number
  pageSize?: number
  keyword?: string
}): Promise<PageResult<AdminTag>> {
  return (await http.get('/admin/tag/page', { params })) as unknown as PageResult<AdminTag>
}

export async function createTag(name: string): Promise<AdminTag> {
  return (await http.post('/admin/tag', { name })) as unknown as AdminTag
}

export async function updateTag(id: number, name: string): Promise<AdminTag> {
  return (await http.put(`/admin/tag/${id}`, { name })) as unknown as AdminTag
}

export async function deleteTag(id: number): Promise<void> {
  await http.delete(`/admin/tag/${id}`)
}

// ---------- 轮播图管理 ----------

export interface AdminCarousel {
  id: number
  imgUrl: string
  targetType: 'ARTICLE' | 'DESTINATION'
  targetId: number
  sort: number
  status: number
  createTime: string
  updateTime: string
}

export interface CarouselSavePayload {
  imgUrl: string
  targetType: 'ARTICLE' | 'DESTINATION'
  targetId: number | null
  sort: number | null
  status: number
}

export async function pageAdminCarousels(params: {
  pageNum?: number
  pageSize?: number
  status?: number
}): Promise<PageResult<AdminCarousel>> {
  return (await http.get('/admin/carousel/page', { params })) as unknown as PageResult<AdminCarousel>
}

export async function createCarousel(payload: CarouselSavePayload): Promise<AdminCarousel> {
  return (await http.post('/admin/carousel', payload)) as unknown as AdminCarousel
}

export async function updateCarousel(id: number, payload: CarouselSavePayload): Promise<AdminCarousel> {
  return (await http.put(`/admin/carousel/${id}`, payload)) as unknown as AdminCarousel
}

export async function updateCarouselStatus(id: number, status: number): Promise<void> {
  await http.put(`/admin/carousel/${id}/status`, { status })
}

export async function deleteCarousel(id: number): Promise<void> {
  await http.delete(`/admin/carousel/${id}`)
}

// ---------- 用户管理 ----------

export interface AdminUser {
  id: number
  username: string
  nickname: string
  avatar: string | null
  intro: string | null
  role: 'USER' | 'ADMIN'
  status: number
  createTime: string
  updateTime: string
}

export async function pageAdminUsers(params: {
  pageNum?: number
  pageSize?: number
  keyword?: string
  status?: number
}): Promise<PageResult<AdminUser>> {
  return (await http.get('/admin/user/page', { params })) as unknown as PageResult<AdminUser>
}

export async function updateUserStatus(id: number, status: number): Promise<void> {
  await http.put(`/admin/user/${id}/status`, { status })
}

// ---------- 评论治理 ----------

export interface AdminCommentItem {
  id: number
  articleId: number
  articleTitle: string | null
  articleStatus: number | null
  articleDeleted: number
  authorId: number
  authorNickname: string | null
  authorAvatar: string | null
  content: string
  createTime: string
}

export async function pageAdminComments(params: {
  pageNum?: number
  pageSize?: number
  keyword?: string
  articleId?: number
}): Promise<PageResult<AdminCommentItem>> {
  return (await http.get('/admin/comment/page', { params })) as unknown as PageResult<AdminCommentItem>
}

export async function deleteAdminComment(id: number): Promise<void> {
  await http.delete(`/admin/comment/${id}`)
}