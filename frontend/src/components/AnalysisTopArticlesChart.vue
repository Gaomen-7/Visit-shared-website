<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { AnalysisTopArticles } from '@/api/adminAnalysis'

const props = defineProps<{ topArticles: AnalysisTopArticles | null }>()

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
  () => props.topArticles,
  () => render(),
)

function render() {
  if (!chartRef.value) {
    return
  }
  const topArticles = props.topArticles
  if (!topArticles || topArticles.articles.length === 0) {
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
          const article = point?.dataIndex === undefined
            ? undefined
            : topArticles.articles[point.dataIndex]
          return article
            ? `${article.title}<br/>点赞 ${article.likeCount} · 收藏 ${article.collectCount}<br/>热度分：${article.heatScore}`
            : ''
        },
      },
      grid: { left: 48, right: 24, top: 32, bottom: 80 },
      xAxis: {
        type: 'category',
        data: topArticles.articles.map((item) => item.title),
        axisLabel: {
          interval: 0,
          rotate: 30,
          formatter: (value: string) => (value.length > 8 ? `${value.slice(0, 8)}…` : value),
        },
      },
      yAxis: { type: 'value', name: '热度分', minInterval: 1 },
      series: [
        {
          name: '热度分',
          type: 'bar',
          barMaxWidth: 28,
          data: topArticles.articles.map((item) => item.heatScore),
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
