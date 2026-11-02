import { http } from './http'
import type { ArticleCard } from './article'

/** 轮播跳转目标类型：只允许前台可执行的攻略详情或目的地聚合页。 */
export type HomeCarouselTargetType = 'ARTICLE' | 'DESTINATION'

/** 首页轮播行：图片可空（前端走占位图），点击按 targetType 路由到对应落点页。 */
export interface HomeCarousel {
  imgUrl: string | null
  targetType: HomeCarouselTargetType
  targetId: number
}

/** 首页热门目的地入口：含封面图（可空，缺失走占位图）与该目的地下前台可见攻略数。 */
export interface HomeDestination {
  id: number
  name: string
  coverImg: string | null
  articleCount: number
}

/** 首页轮播：仅启用未删项，已按排序值升序，条数由后台控制（无前端上限）。 */
export async function listHomeCarousels(): Promise<HomeCarousel[]> {
  return (await http.get('/home/carousel')) as unknown as HomeCarousel[]
}

/** 热门攻略固定 8 条（最热公式，仅前台可见）。 */
export async function listHotArticles(): Promise<ArticleCard[]> {
  return (await http.get('/home/article/hot')) as unknown as ArticleCard[]
}

/** 最新发布固定 8 条（create_time DESC、并列 id DESC，仅前台可见）。 */
export async function listLatestArticles(): Promise<ArticleCard[]> {
  return (await http.get('/home/article/latest')) as unknown as ArticleCard[]
}

/** 热门目的地固定 6 个入口（前台可见攻略数 DESC、并列 id ASC）。 */
export async function listHotDestinations(): Promise<HomeDestination[]> {
  return (await http.get('/home/destination/hot')) as unknown as HomeDestination[]
}

/** 猜你喜欢：登录用户的个性化推荐（登录档）；游客态由首页按登录态分支跳过请求。 */
export async function listRecommendArticles(): Promise<ArticleCard[]> {
  return (await http.get('/home/article/recommend')) as unknown as ArticleCard[]
}
