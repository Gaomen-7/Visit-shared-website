import { describe, expect, it } from 'vitest'
import {
  actionsForStatus,
  countBodyImages,
  emptyForm,
  hasSubstantiveContent,
  needsWithdrawConfirm,
  validateDraft,
  validateSubmit,
  type ArticleFormState,
} from './articleForm'

function fullForm(overrides: Partial<ArticleFormState> = {}): ArticleFormState {
  return {
    ...emptyForm(),
    title: '三亚五日自由行',
    destinationId: 1,
    tagIds: [1],
    coverImg: '/uploads/2026/12/25/a.jpg',
    content: '<p>第一天入住亚龙湾</p>',
    days: 5,
    cost: 2000,
    ...overrides,
  }
}

describe('validateDraft 存草稿档', () => {
  it('仅标题即可存草稿', () => {
    expect(validateDraft({ ...emptyForm(), title: '只有标题' })).toBeNull()
  })

  it('标题为空或超 50 字被拦截', () => {
    expect(validateDraft(emptyForm())?.field).toBe('title')
    expect(validateDraft({ ...emptyForm(), title: '   ' })?.field).toBe('title')
    expect(validateDraft({ ...emptyForm(), title: '字'.repeat(51) })?.message).toBe('标题长度需为 1-50 个字符')
  })

  it('已填写的可选字段仍须合法：标签 >3、天数越界、花费越界、正文超长', () => {
    expect(validateDraft({ ...emptyForm(), title: 't', tagIds: [1, 2, 3, 4] })?.field).toBe('tagIds')
    expect(validateDraft({ ...emptyForm(), title: 't', days: 0 })?.field).toBe('days')
    expect(validateDraft({ ...emptyForm(), title: 't', days: 366 })?.field).toBe('days')
    expect(validateDraft({ ...emptyForm(), title: 't', cost: -1 })?.field).toBe('cost')
    expect(validateDraft({ ...emptyForm(), title: 't', cost: 1000000 })?.field).toBe('cost')
    expect(validateDraft({ ...emptyForm(), title: 't', content: 'x'.repeat(50001) })?.field).toBe('content')
  })
})

describe('validateSubmit 提交审核档', () => {
  it('填写完整时通过', () => {
    expect(validateSubmit(fullForm())).toBeNull()
  })

  it('缺少目的地 / 标签 / 封面 / 正文分别被拦截', () => {
    expect(validateSubmit(fullForm({ destinationId: null }))?.field).toBe('destinationId')
    expect(validateSubmit(fullForm({ tagIds: [] }))?.field).toBe('tagIds')
    expect(validateSubmit(fullForm({ tagIds: [1, 2, 3, 4] }))?.field).toBe('tagIds')
    expect(validateSubmit(fullForm({ coverImg: '' }))?.field).toBe('coverImg')
    expect(validateSubmit(fullForm({ content: '<p><br></p>' }))?.field).toBe('content')
    expect(validateSubmit(fullForm({ content: '<p>&nbsp;</p>' }))?.field).toBe('content')
  })

  it('仅图片正文视为有内容，但超过 20 张配图被拦截', () => {
    const img = '<img src="/uploads/a.jpg">'
    expect(validateSubmit(fullForm({ content: img }))).toBeNull()
    const tooMany = img.repeat(21)
    expect(validateSubmit(fullForm({ content: tooMany }))?.field).toBe('content')
  })

  it('草稿档问题优先暴露（标题为空时不报提交字段）', () => {
    expect(validateSubmit({ ...emptyForm(), title: '' })?.field).toBe('title')
  })
})

describe('hasSubstantiveContent / countBodyImages', () => {
  it('空标签与 &nbsp; 不算实质内容', () => {
    expect(hasSubstantiveContent('')).toBe(false)
    expect(hasSubstantiveContent('<h2>  </h2>')).toBe(false)
    expect(hasSubstantiveContent('<p>&nbsp;</p>')).toBe(false)
  })

  it('纯文本或图片算实质内容', () => {
    expect(hasSubstantiveContent('<p>你好</p>')).toBe(true)
    expect(hasSubstantiveContent('<img src="/uploads/a.jpg">')).toBe(true)
  })

  it('配图计数只统计 img 标签', () => {
    expect(countBodyImages('<p>a</p><img src="1"><img src="2">')).toBe(2)
    expect(countBodyImages('<p>image</p>')).toBe(0)
  })
})

describe('「我的发布」操作矩阵与编辑即撤回', () => {
  it('待审态仅可预览，编辑/提交/删除全部锁定', () => {
    expect(actionsForStatus(1)).toEqual({
      edit: false,
      submit: false,
      remove: false,
      preview: true,
      lockHint: '攻略待审核中，暂不可编辑、提交或删除',
    })
  })

  it('草稿、驳回、下架可编辑/快捷提交/删除', () => {
    for (const status of [0, 3, 4]) {
      const actions = actionsForStatus(status)
      expect(actions.edit).toBe(true)
      expect(actions.submit).toBe(true)
      expect(actions.remove).toBe(true)
      expect(actions.preview).toBe(true)
    }
  })

  it('已通过无快捷提交入口（编辑即撤回），仍可编辑/预览/删除', () => {
    const actions = actionsForStatus(2)
    expect(actions.edit).toBe(true)
    expect(actions.submit).toBe(false)
    expect(actions.remove).toBe(true)
    expect(actions.preview).toBe(true)
  })

  it('仅已通过态保存需要二次撤回确认', () => {
    expect(needsWithdrawConfirm(2)).toBe(true)
    expect(needsWithdrawConfirm(0)).toBe(false)
    expect(needsWithdrawConfirm(3)).toBe(false)
    expect(needsWithdrawConfirm(4)).toBe(false)
  })
})