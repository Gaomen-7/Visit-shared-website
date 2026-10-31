import { http } from './http'

/** 攻略五态分布（未删除攻略按 status 分组计数）：0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。 */
export interface ArticleStatusDistribution {
  draft: number
  pending: number
  approved: number
  rejected: number
  off: number
}

/** 看板热门攻略 TOP10 行：仅前台可见攻略，热度分 = likeCount + collectCount。 */
export interface AdminTopArticle {
  id: number
  title: string
  likeCount: number
  collectCount: number
  heatScore: number
}

/** 数据看板单一 overview 聚合：四项指标 + 五态分布 + TOP10。 */
export interface AdminOverview {
  userTotal: number
  articleTotal: number
  todayNewUsers: number
  todayNewArticles: number
  statusDistribution: ArticleStatusDistribution
  topArticles: AdminTopArticle[]
}

/** 看板聚合（ADMIN 档，纯只读）：一次取齐四项指标、五态分布与热门攻略 TOP10。 */
export async function getAdminOverview(): Promise<AdminOverview> {
  return (await http.get('/admin/stats/overview')) as unknown as AdminOverview
}
