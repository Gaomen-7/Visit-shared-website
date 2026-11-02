<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { AnalysisTrend } from '@/api/adminAnalysis'

const props = defineProps<{ trend: AnalysisTrend | null }>()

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
  () => props.trend,
  () => render(),
)

function render() {
  if (!chartRef.value) {
    return
  }
  const trend = props.trend
  if (!trend || trend.dates.length === 0) {
    chart?.clear()
    return
  }
  chart ??= echarts.init(chartRef.value)
  chart.setOption(
    {
      tooltip: { trigger: 'axis' },
      grid: { left: 48, right: 24, top: 32, bottom: 56 },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        data: trend.dates.map((date) => date.slice(5)),
      },
      legend: { top: 0, right: 0 },
      yAxis: { type: 'value', name: '数量', minInterval: 1 },
      series: [
        {
          name: '攻略发布量',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          areaStyle: { opacity: 0.08 },
          data: trend.articleCounts,
        },
        {
          name: '注册用户数',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          data: trend.userCounts,
        },
        {
          name: '点赞数',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          data: trend.likeCounts,
        },
        {
          name: '收藏数',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          data: trend.collectCounts,
        },
        {
          name: '评论数',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          data: trend.commentCounts,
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
