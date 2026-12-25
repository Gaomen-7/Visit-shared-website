/** 攻略五态（SRS §1.3）：0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。 */

export type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

export interface ArticleStatusMeta {
  label: string
  type: TagType
}

export const ARTICLE_STATUS_META: Record<number, ArticleStatusMeta> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '待审核', type: 'warning' },
  2: { label: '已通过', type: 'success' },
  3: { label: '已驳回', type: 'danger' },
  4: { label: '已下架', type: 'danger' },
}

export function statusMeta(status: number | null | undefined): ArticleStatusMeta {
  if (status === null || status === undefined) {
    return { label: '未知', type: 'info' }
  }
  return ARTICLE_STATUS_META[status] ?? { label: `状态${status}`, type: 'info' }
}

/** 状态筛选项（我的发布 chip / 后台攻略审核下拉共用）。 */
export const ARTICLE_STATUS_OPTIONS = [
  { value: 0, label: '草稿' },
  { value: 1, label: '待审核' },
  { value: 2, label: '已通过' },
  { value: 3, label: '已驳回' },
  { value: 4, label: '已下架' },
]