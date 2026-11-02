import { http } from './http'
import type { AdminTopArticle, ArticleStatusDistribution } from './adminDashboard'

/** 数据分析页时间范围：近 7 天 / 近 30 天 / 全部（缺省由后端取近 30 天）。 */
export type AnalysisRange = '7d' | '30d' | 'all'

/**
 * 趋势折线：dates 与各计数数组下标一一对应，无数据的天已补 0。
 */
export interface AnalysisTrend {
  range: AnalysisRange
  dates: string[]
  articleCounts: number[]
  /** 注册用户数：未删除用户按 user.create_time 日期分桶。 */
  userCounts: number[]
  /** 点赞数：like_record 按 create_time 日期分桶（取消即删行）。 */
  likeCounts: number[]
  /** 收藏数：collect_record 按 create_time 日期分桶。 */
  collectCounts: number[]
  /** 评论数：未逻辑删 comment 按 create_time 日期分桶。 */
  commentCounts: number[]
}

/** 用户状态分布（未删除注册用户）：1 启用 / 0 禁用，两项之和等于未删除用户总数。 */
export interface AnalysisUserStatusDistribution {
  enabled: number
  disabled: number
}

/** 活跃用户 TOP10 行：四项行为数合计即活跃度，并列按 userId 升序。 */
export interface AnalysisActiveUser {
  userId: number
  nickname: string
  articleCount: number
  likeCount: number
  collectCount: number
  commentCount: number
  activityScore: number
}

/**
 * 内容画像总览块：前台可见攻略用到的标签种类数与覆盖目的地数，累计快照，不随时间范围变化。
 */
export interface AnalysisContentProfile {
  tagCount: number
  destinationCount: number
}

/**
 * 总览：内容维度（攻略总数 + 五态占比）+ 用户维度（状态分布 + 活跃用户 TOP10）+ 互动维度（互动率）
 * + 内容画像块（标签种类数 / 覆盖目的地数）。
 * 各块都为全站累计快照，不随时间范围变化；内容五态之和恒等于攻略总数。
 *
 * 互动率 =（点赞 + 收藏 + 评论总数）/ 浏览量总数，统计范围为未删除全状态攻略，分母为 0 时记 0。
 */
export interface AnalysisOverview {
  range: AnalysisRange
  articleTotal: number
  statusDistribution: ArticleStatusDistribution
  userStatusDistribution: AnalysisUserStatusDistribution
  activeUsers: AnalysisActiveUser[]
  interactionRate: number
  contentProfile: AnalysisContentProfile
}

/** 热门攻略 TOP10：仅前台可见 + 最热公式，按所选时间范围筛选 create_time。 */
export interface AnalysisTopArticles {
  range: AnalysisRange
  articles: AdminTopArticle[]
}

/** 标签词云的一项：结构化标签计数，不做正文分词。 */
export interface AnalysisTagCount {
  name: string
  value: number
}

/** 标签词云：仅前台可见攻略、标签未逻辑删，按出现次数 DESC 取 TOP 30，累计快照。 */
export interface AnalysisTagCloud {
  range: AnalysisRange
  tags: AnalysisTagCount[]
}

/** 目的地热度排行的一行。 */
export interface AnalysisDestinationCount {
  destinationId: number
  name: string
  count: number
}

/** 目的地热度：仅前台可见攻略按 destination_id 计数 DESC、并列 id ASC，取 TOP 10，累计快照。 */
export interface AnalysisDestinationRank {
  range: AnalysisRange
  destinations: AnalysisDestinationCount[]
}

/** 发布时段热力的一格：weekday 0 为周一 … 6 为周日，hour 为 0–23。 */
export interface AnalysisActiveHourCell {
  weekday: number
  hour: number
  count: number
}

/** 发布时段热力：create_time 的「周几 × 小时」7×24 交叉计数，只统计前台可见攻略，受 range 约束。 */
export interface AnalysisActiveHour {
  range: AnalysisRange
  weekdays: number[]
  hours: number[]
  cells: AnalysisActiveHourCell[]
}

function rangeParams(range?: AnalysisRange) {
  return range ? { params: { range } } : undefined
}

/**
 * 趋势接口（ADMIN 档，纯只读）。
 * 不传 range 时请求不带该查询参数，由后端按缺省近 30 天处理；非法 range 后端返回 400。
 */
export async function getAnalysisTrend(range?: AnalysisRange): Promise<AnalysisTrend> {
  return (await http.get('/admin/analysis/trend', rangeParams(range))) as unknown as AnalysisTrend
}

/** 总览（ADMIN 档，纯只读）：内容维度 + 用户维度 + 互动维度，内容口径与看板一致。 */
export async function getAnalysisOverview(range?: AnalysisRange): Promise<AnalysisOverview> {
  return (await http.get('/admin/analysis/overview', rangeParams(range))) as unknown as AnalysisOverview
}

/** 热门攻略 TOP10（ADMIN 档，纯只读）：仅前台可见 + 最热公式，按 range 筛选。 */
export async function getAnalysisTopArticles(range?: AnalysisRange): Promise<AnalysisTopArticles> {
  return (await http.get('/admin/analysis/topArticles', rangeParams(range))) as unknown as AnalysisTopArticles
}

/** 标签词云（ADMIN 档，纯只读）：仅前台可见攻略的标签计数 TOP 30。 */
export async function getAnalysisTagCloud(range?: AnalysisRange): Promise<AnalysisTagCloud> {
  return (await http.get('/admin/analysis/tagCloud', rangeParams(range))) as unknown as AnalysisTagCloud
}

/** 目的地热度（ADMIN 档，纯只读）：仅前台可见攻略的 destination 计数 TOP 10。 */
export async function getAnalysisDestinationRank(range?: AnalysisRange): Promise<AnalysisDestinationRank> {
  return (await http.get('/admin/analysis/destinationRank', rangeParams(range))) as unknown as AnalysisDestinationRank
}

/** 发布时段热力（ADMIN 档，纯只读）：前台可见攻略的「周几 × 小时」7×24 计数，受 range 约束。 */
export async function getAnalysisActiveHour(range?: AnalysisRange): Promise<AnalysisActiveHour> {
  return (await http.get('/admin/analysis/activeHour', rangeParams(range))) as unknown as AnalysisActiveHour
}
