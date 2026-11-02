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
  if (!overview) {
    chart?.clear()
    return
  }
  chart ??= echarts.init(chartRef.value)
  chart.setOption(
    {
      tooltip: { trigger: 'item', formatter: '{b}：{c} 人（{d}%）' },
      legend: { orient: 'vertical', right: 16, top: 'center' },
      series: [
        {
          name: '用户状态分布',
          type: 'pie',
          radius: ['42%', '68%'],
          center: ['36%', '50%'],
          data: [
            { name: '启用', value: overview.userStatusDistribution.enabled },
            { name: '禁用', value: overview.userStatusDistribution.disabled },
          ],
          label: { formatter: '{b}\n{c} 人' },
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
