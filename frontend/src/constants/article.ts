/** 攻略五态的前端唯一展示口径：徽标文案与 Element Plus tag 类型。 */
export type ArticleTagType = '' | 'info' | 'success' | 'warning' | 'danger'

export interface ArticleStatusMeta {
  label: string
  type: ArticleTagType
}

export const ARTICLE_STATUS_META: Record<number, ArticleStatusMeta> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '待审', type: 'warning' },
  2: { label: '通过', type: 'success' },
  3: { label: '驳回', type: 'danger' },
  4: { label: '下架', type: 'info' },
}

export function articleStatusMeta(status: number): ArticleStatusMeta {
  return ARTICLE_STATUS_META[status] ?? { label: '未知', type: 'info' }
}

export function articleStatusLabel(status: number): string {
  return articleStatusMeta(status).label
}
