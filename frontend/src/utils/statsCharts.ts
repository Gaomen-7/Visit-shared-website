import type { AdminRankItem, AdminStatusCount, AdminTrendPoint } from '@/api/admin'
import type { ChartOption } from './echarts'

/** 五态固定配色：0 草稿 / 1 待审 / 2 已通过 / 3 已驳回 / 4 已下架（区分度高且对齐后台状态语义）。 */
export const STATUS_PIE_COLORS = ['#909399', '#e6a23c', '#67c23a', '#f56c6c', '#9b59b6']
const EXTRA_PALETTE = ['#409eff', '#36cfc9', '#597ef7', '#9254de']

export function statusColor(status: number): string {
  return STATUS_PIE_COLORS[status] ?? EXTRA_PALETTE[status % EXTRA_PALETTE.length]
}

/** 近 N 天新增用户 / 新增攻略双折线图 option。 */
export function buildTrendOption(trend: AdminTrendPoint[]): ChartOption {
  return {
    tooltip: { trigger: 'axis' },
    legend: { top: 0, data: ['新增用户', '新增攻略'] },
    grid: { left: 44, right: 20, top: 40, bottom: 30 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: trend.map((p) => p.date),
      axisLabel: { formatter: (value: string) => value.slice(5) },
    },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: '新增用户',
        type: 'line',
        smooth: true,
        data: trend.map((p) => p.userCount),
        itemStyle: { color: '#409eff' },
        areaStyle: { opacity: 0.08 },
      },
      {
        name: '新增攻略',
        type: 'line',
        smooth: true,
        data: trend.map((p) => p.articleCount),
        itemStyle: { color: '#67c23a' },
        areaStyle: { opacity: 0.08 },
      },
    ],
  }
}

/** 攻略五态分布环形图 option：按后端固定顺序展示，颜色按 status 映射而非数组下标。 */
export function buildStatusPieOption(items: AdminStatusCount[]): ChartOption {
  return {
    tooltip: { trigger: 'item', formatter: '{b}: {c} 篇 ({d}%)' },
    legend: { bottom: 0, data: items.map((i) => i.label) },
    series: [
      {
        name: '攻略五态分布',
        type: 'pie',
        radius: ['46%', '68%'],
        center: ['50%', '46%'],
        avoidLabelOverlap: true,
        label: { formatter: '{b}: {c} ({d}%)' },
        data: items.map((i) => ({
          name: i.label,
          value: i.count,
          itemStyle: { color: statusColor(i.status) },
        })),
      },
    ],
  }
}

/** 热门目的地攻略数纵向柱状图 option（保持后端 articleCount DESC, id ASC 顺序）。 */
export function buildDestinationBarOption(items: AdminRankItem[]): ChartOption {
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 44, right: 20, top: 24, bottom: 48 },
    xAxis: {
      type: 'category',
      data: items.map((i) => i.name),
      axisLabel: { interval: 0, rotate: items.length > 6 ? 24 : 0 },
    },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: '公开攻略数',
        type: 'bar',
        barMaxWidth: 42,
        itemStyle: { color: '#409eff', borderRadius: [4, 4, 0, 0] },
        data: items.map((i) => i.articleCount),
      },
    ],
  }
}

/** 热门标签横向柱状图 option：反转数据使第 1 名显示在 y 轴顶部。 */
export function buildTagBarOption(items: AdminRankItem[]): ChartOption {
  const ordered = [...items].reverse()
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 70, right: 36, top: 24, bottom: 30 },
    xAxis: { type: 'value', minInterval: 1 },
    yAxis: { type: 'category', data: ordered.map((i) => i.name) },
    series: [
      {
        name: '关联公开攻略数',
        type: 'bar',
        barMaxWidth: 22,
        itemStyle: { color: '#36cfc9', borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right' },
        data: ordered.map((i) => i.articleCount),
      },
    ],
  }
}

export function hasTrendActivity(trend: AdminTrendPoint[] | undefined): boolean {
  return (trend ?? []).some((p) => p.userCount > 0 || p.articleCount > 0)
}

export function hasStatusActivity(items: AdminStatusCount[] | undefined): boolean {
  return (items ?? []).some((i) => i.count > 0)
}
