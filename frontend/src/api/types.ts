/** 跨模块共享的接口类型（字段命名一律对齐方案 §8.1 camelCase）。 */

export interface PageResult<T> {
  records: T[]
  total: number
  pages: number
}

export interface ArticleTag {
  id: number
  name: string
}

/** 攻略卡片 VO（方案 §8.4：热门 / 最新区块与目的地聚合页列表三处统一，11 件）。 */
export interface ArticleCard {
  id: number
  title: string
  coverImg: string | null
  authorNickname: string | null
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  days: number | null
  cost: number | null
  createTime: string
}

/** 攻略列表页行（卡片 11 件 + 目的地与标签）。 */
export interface ArticleListItem extends ArticleCard {
  destinationId: number | null
  destinationName: string | null
  tags: ArticleTag[]
}

/** 攻略详情（FR-ART-04）。 */
export interface ArticleDetail {
  id: number
  title: string
  content: string
  coverImg: string | null
  destinationId: number | null
  destinationName: string | null
  tags: ArticleTag[]
  authorId: number
  authorNickname: string | null
  authorAvatar: string | null
  days: number | null
  cost: number | null
  viewCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  status: number
  rejectReason: string | null
  liked: boolean
  collected: boolean
  createTime: string
  updateTime: string
}

export interface ArticleWriteResult {
  id: number
  status: number
  title: string
  updateTime: string
}

export interface ArticleSavePayload {
  action: 'DRAFT' | 'SUBMIT'
  title: string
  destinationId: number | null
  tagIds: number[]
  coverImg: string | null
  content: string
  days: number | null
  cost: number | null
}

export interface CommentItem {
  id: number
  articleId: number
  authorId: number
  authorNickname: string | null
  authorAvatar: string | null
  content: string
  createTime: string
}

export interface LikeState {
  articleId: number
  liked: boolean
  likeCount: number
}

export interface CollectState {
  articleId: number
  collected: boolean
  collectCount: number
}