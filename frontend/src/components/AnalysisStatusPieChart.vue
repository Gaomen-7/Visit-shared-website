<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { AnalysisOverview } from '@/api/adminAnalysis'
import type { ArticleStatusDistribution } from '@/api/adminDashboard'
import { articleStatusLabel } from '@/constants/article'

const props = defineProps<{ overview: AnalysisOverview | null }>()

const STATUS_ITEMS: Array<{ key: keyof ArticleStatusDistribution; status: number }> = [
  { key: 'draft', status: 0 },
  { key: 'pending', status: 1 },
  { key: 'approved', status: 2 },
  { key: 'rejected', status: 3 },
  { key: 'off', status: 4 },
]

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
  if (!overview) {
    chart?.clear()
    return
  }
  chart ??= echarts.init(chartRef.value)
  chart.setOption(
    {
      tooltip: { trigger: 'item', formatter: '{b}：{c} 篇（{d}%）' },
      legend: { orient: 'vertical', right: 16, top: 'center' },
      series: [
        {
          name: '攻略五态占比',
          type: 'pie',
          radius: ['42%', '68%'],
          center: ['36%', '50%'],
          data: STATUS_ITEMS.map((item) => ({
            name: articleStatusLabel(item.status),
            value: overview.statusDistribution[item.key],
          })),
          label: { formatter: '{b}\n{c} 篇' },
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
