import { http } from './http'
import type { ArticleCard } from './types'

/** 首页轮播项（仅启用项，按 sort ASC）。 */
export interface HomeCarouselItem {
  imgUrl: string
  targetType: 'ARTICLE' | 'DESTINATION'
  targetId: number
}

/** 首页热门目的地（按前台可见攻略数 DESC，固定取 6 个）。 */
export interface HotDestinationItem {
  id: number
  name: string
  coverImg: string | null
  articleCount: number
}

export async function getCarousel(): Promise<HomeCarouselItem[]> {
  return (await http.get('/home/carousel')) as unknown as HomeCarouselItem[]
}

export async function getHotArticles(): Promise<ArticleCard[]> {
  return (await http.get('/home/article/hot')) as unknown as ArticleCard[]
}

export async function getLatestArticles(): Promise<ArticleCard[]> {
  return (await http.get('/home/article/latest')) as unknown as ArticleCard[]
}

export async function getHotDestinations(): Promise<HotDestinationItem[]> {
  return (await http.get('/home/destination/hot')) as unknown as HotDestinationItem[]
}