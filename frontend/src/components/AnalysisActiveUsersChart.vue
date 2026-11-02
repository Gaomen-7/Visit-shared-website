<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { AnalysisOverview } from '@/api/adminAnalysis'

const props = defineProps<{ overview: AnalysisOverview | null }>()

const chartRef = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null

onMounted(() => {
  window.addEventListener('resize', resize)
  render()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  chart?.dispose()
  chart = null
})

watch(
  () => props.overview,
  () => render(),
)

function render() {
  if (!chartRef.value) {
    return
  }
  const overview = props.overview
  const users = overview?.activeUsers ?? []
  if (users.length === 0) {
    chart?.clear()
    return
  }
  chart ??= echarts.init(chartRef.value)
  chart.setOption(
    {
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (params: unknown) => {
          const first = Array.isArray(params) ? params[0] : params
          const point = first as { dataIndex?: number } | undefined
          const user = point?.dataIndex === undefined ? undefined : users[point.dataIndex]
          return user
            ? `${user.nickname}<br/>发布 ${user.articleCount} · 点赞 ${user.likeCount}`
                + ` · 收藏 ${user.collectCount} · 评论 ${user.commentCount}`
                + `<br/>活跃度：${user.activityScore}`
            : ''
        },
      },
      grid: { left: 96, right: 32, top: 24, bottom: 32 },
      xAxis: { type: 'value', name: '活跃度', minInterval: 1 },
      yAxis: {
        type: 'category',
        inverse: true,
        data: users.map((user) => user.nickname),
        axisLabel: { formatter: (value: string) => (value.length > 8 ? `${value.slice(0, 8)}…` : value) },
      },
      series: [
        {
          name: '活跃度',
          type: 'bar',
          barMaxWidth: 18,
          data: users.map((user) => user.activityScore),
        },
      ],
    },
    true,
  )
}

function resize() {
  chart?.resize()
}
</script>

<template>
  <div ref="chartRef" class="chart" />
</template>

<style scoped>
.chart {
  height: 320px;
}
</style>
