import { describe, expect, it } from 'vitest'
import {
  buildDestinationBarOption,
  buildStatusPieOption,
  buildTagBarOption,
  buildTrendOption,
  hasStatusActivity,
  hasTrendActivity,
  STATUS_PIE_COLORS,
  statusColor,
} from './statsCharts'

describe('statsCharts 纯 option 构造函数', () => {
  it('趋势折线图：日期与两条曲线逐点对齐，空数组安全兜底', () => {
    const points = [
      { date: '2026-12-24', userCount: 2, articleCount: 5 },
      { date: '2026-12-25', userCount: 1, articleCount: 3 },
    ]
    const opt = buildTrendOption(points) as Record<string, any>
    expect(opt.xAxis.data).toEqual(['2026-12-24', '2026-12-25'])
    expect(opt.series).toHaveLength(2)
    expect(opt.series[0].data).toEqual([2, 1])
    expect(opt.series[1].data).toEqual([5, 3])
    expect(opt.series[0].type).toBe('line')
    expect(opt.xAxis.axisLabel.formatter('2026-12-25')).toBe('12-25')

    const empty = buildTrendOption([]) as Record<string, any>
    expect(empty.xAxis.data).toEqual([])
    expect(empty.series[0].data).toEqual([])
    expect(empty.series[1].data).toEqual([])
  })

  it('五态环形图：按 status 映射固定五色，radius 为环形，标签与数值保留', () => {
    const items = [
      { status: 2, label: '已通过', count: 15 },
      { status: 0, label: '草稿', count: 1 },
    ]
    const opt = buildStatusPieOption(items) as Record<string, any>
    expect(opt.series[0].type).toBe('pie')
    expect(opt.series[0].radius).toEqual(['46%', '68%'])
    expect(opt.series[0].data[0]).toEqual({
      name: '已通过',
      value: 15,
      itemStyle: { color: STATUS_PIE_COLORS[2] },
    })
    expect(opt.series[0].data[1].itemStyle.color).toBe(STATUS_PIE_COLORS[0])
    expect(opt.legend.data).toEqual(['已通过', '草稿'])
    expect(statusColor(99)).toBeTypeOf('string')
  })

  it('目的地纵向柱状图：保持后端顺序与数值', () => {
    const items = [
      { id: 1, name: '三亚', articleCount: 5 },
      { id: 4, name: '成都', articleCount: 3 },
    ]
    const opt = buildDestinationBarOption(items) as Record<string, any>
    expect(opt.xAxis.type).toBe('category')
    expect(opt.xAxis.data).toEqual(['三亚', '成都'])
    expect(opt.yAxis.type).toBe('value')
    expect(opt.series[0].data).toEqual([5, 3])
  })

  it('标签横向柱状图：反转使第一名在 y 轴顶部且不改原数组', () => {
    const items = [
      { id: 2, name: '海岛', articleCount: 9 },
      { id: 1, name: '美食', articleCount: 4 },
      { id: 3, name: '古城', articleCount: 1 },
    ]
    const snapshot = items.map((i) => i.id)
    const opt = buildTagBarOption(items) as Record<string, any>
    expect(opt.xAxis.type).toBe('value')
    expect(opt.yAxis.type).toBe('category')
    expect(opt.yAxis.data).toEqual(['古城', '美食', '海岛'])
    expect(opt.series[0].data).toEqual([1, 4, 9])
    expect(items.map((i) => i.id)).toEqual(snapshot)
  })

  it('空态判断：全零与空列表均为无活动数据', () => {
    expect(hasTrendActivity([])).toBe(false)
    expect(hasTrendActivity([{ date: '2026-12-25', userCount: 0, articleCount: 0 }])).toBe(false)
    expect(hasTrendActivity([{ date: '2026-12-25', userCount: 0, articleCount: 1 }])).toBe(true)
    expect(hasTrendActivity(undefined)).toBe(false)

    expect(hasStatusActivity([{ status: 0, label: '草稿', count: 0 }])).toBe(false)
    expect(hasStatusActivity([{ status: 3, label: '已驳回', count: 2 }])).toBe(true)
    expect(hasStatusActivity(undefined)).toBe(false)
  })
})
