/** 攻略表单与「我的发布」操作矩阵的纯函数（GDD FR-ART-01 / FR-USER-04），供页面与单测共用。 */

export interface ArticleFormState {
  title: string
  destinationId: number | null
  tagIds: number[]
  coverImg: string
  content: string
  days: number | null
  cost: number | null
}

export interface FormIssue {
  field: keyof ArticleFormState
  message: string
}

export const LIMITS = {
  titleMax: 50,
  contentMax: 50000,
  tagMax: 3,
  daysMin: 1,
  daysMax: 365,
  costMin: 0,
  costMax: 999999,
  bodyImageMax: 20,
} as const

export function emptyForm(): ArticleFormState {
  return {
    title: '',
    destinationId: null,
    tagIds: [],
    coverImg: '',
    content: '',
    days: null,
    cost: null,
  }
}

/** 正文是否含实质内容：纯文本非空，或至少含一张 <img>（与后端 hasSubstantiveContent 同口径）。 */
export function hasSubstantiveContent(html: string): boolean {
  if (/<img\b/i.test(html)) return true
  const text = html
    .replace(/<[^>]*>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .trim()
  return text.length > 0
}

export function countBodyImages(html: string): number {
  return (html.match(/<img\b/gi) ?? []).length
}

/** 存草稿档校验（草稿最小要求仅标题；已填写的可选字段仍须合法）。返回首个问题或 null。 */
export function validateDraft(form: ArticleFormState): FormIssue | null {
  const title = form.title.trim()
  if (!title) return { field: 'title', message: '请填写标题' }
  if (title.length > LIMITS.titleMax) return { field: 'title', message: '标题长度需为 1-50 个字符' }
  if (form.tagIds.length > LIMITS.tagMax) return { field: 'tagIds', message: '标签最多选择 3 个' }
  if (form.days !== null && (form.days < LIMITS.daysMin || form.days > LIMITS.daysMax)) {
    return { field: 'days', message: '行程天数需为 1-365 的整数' }
  }
  if (form.cost !== null && (form.cost < LIMITS.costMin || form.cost > LIMITS.costMax)) {
    return { field: 'cost', message: '人均花费需为 0-999999 的整数' }
  }
  if (form.content.length > LIMITS.contentMax) {
    return { field: 'content', message: '正文长度不能超过 50000 个字符' }
  }
  return null
}

/** 提交审核档校验（GDD FR-ART-01 字段规则表提交列）。 */
export function validateSubmit(form: ArticleFormState): FormIssue | null {
  const draftIssue = validateDraft(form)
  if (draftIssue) return draftIssue
  if (form.destinationId === null) return { field: 'destinationId', message: '提交审核必须选择目的地' }
  if (form.tagIds.length < 1) return { field: 'tagIds', message: '提交审核需选择 1-3 个标签' }
  if (!form.coverImg.trim()) return { field: 'coverImg', message: '提交审核必须上传封面图' }
  if (!hasSubstantiveContent(form.content)) return { field: 'content', message: '提交审核必须填写正文内容' }
  if (countBodyImages(form.content) > LIMITS.bodyImageMax) {
    return { field: 'content', message: '正文配图最多 20 张' }
  }
  return null
}

export interface ArticleActionMatrix {
  edit: boolean
  submit: boolean
  remove: boolean
  preview: boolean
  lockHint: string
}

/** 「我的发布」操作矩阵（GDD FR-USER-04）：待审仅预览，其余四态可编辑/预览/删除，草稿与驳回/下架可快捷提交。 */
export function actionsForStatus(status: number): ArticleActionMatrix {
  if (status === 1) {
    return { edit: false, submit: false, remove: false, preview: true, lockHint: '攻略待审核中，暂不可编辑、提交或删除' }
  }
  return {
    edit: true,
    submit: status === 0 || status === 3 || status === 4,
    remove: true,
    preview: true,
    lockHint: '',
  }
}

/** 编辑已通过攻略保存即撤回为草稿（GDD §0.1 编辑即撤回），需二次确认。 */
export function needsWithdrawConfirm(status: number): boolean {
  return status === 2
}