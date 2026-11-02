<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { AnalysisDestinationRank } from '@/api/adminAnalysis'

const props = defineProps<{ destinationRank: AnalysisDestinationRank | null }>()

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
  () => props.destinationRank,
  () => render(),
)

function render() {
  if (!chartRef.value) {
    return
  }
  const destinationRank = props.destinationRank
  const destinations = destinationRank?.destinations ?? []
  if (destinations.length === 0) {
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
          const destination = point?.dataIndex === undefined
            ? undefined
            : destinations[point.dataIndex]
          return destination ? `${destination.name}：${destination.count} 篇` : ''
        },
      },
      grid: { left: 72, right: 32, top: 24, bottom: 32 },
      xAxis: { type: 'value', name: '攻略数', minInterval: 1 },
      yAxis: {
        type: 'category',
        inverse: true,
        data: destinations.map((item) => item.name),
        axisLabel: { formatter: (value: string) => (value.length > 8 ? `${value.slice(0, 8)}…` : value) },
      },
      series: [
        {
          name: '攻略数',
          type: 'bar',
          barMaxWidth: 18,
          data: destinations.map((item) => item.count),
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
