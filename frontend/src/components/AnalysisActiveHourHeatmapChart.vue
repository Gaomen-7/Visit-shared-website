<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { AnalysisActiveHour } from '@/api/adminAnalysis'

const WEEKDAY_LABELS = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

const props = defineProps<{ activeHour: AnalysisActiveHour | null }>()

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
  () => props.activeHour,
  () => render(),
)

function render() {
  if (!chartRef.value) {
    return
  }
  const activeHour = props.activeHour
  if (!activeHour || activeHour.cells.length === 0) {
    chart?.clear()
    return
  }
  chart ??= echarts.init(chartRef.value)
  const maxCount = Math.max(1, ...activeHour.cells.map((cell) => cell.count))
  chart.setOption(
    {
      tooltip: {
        formatter: (params: { value?: [number, number, number] }) => {
          const [hour, weekday, count] = params.value ?? [0, 0, 0]
          return `${WEEKDAY_LABELS[weekday] ?? ''} ${hour} 时：${count} 篇`
        },
      },
      grid: { left: 56, right: 24, top: 16, bottom: 72 },
      xAxis: {
        type: 'category',
        data: activeHour.hours.map((hour) => `${hour}时`),
        axisLabel: { interval: 1, fontSize: 10 },
      },
      yAxis: {
        type: 'category',
        data: activeHour.weekdays.map((weekday) => WEEKDAY_LABELS[weekday] ?? String(weekday)),
      },
      visualMap: {
        min: 0,
        max: maxCount,
        calculable: true,
        orient: 'horizontal',
        left: 'center',
        bottom: 8,
        inRange: { color: ['#f2f7fb', '#9ecae1', '#3182bd', '#08306b'] },
      },
      series: [
        {
          name: '发布量',
          type: 'heatmap',
          data: activeHour.cells.map((cell) => [cell.hour, cell.weekday, cell.count]),
          label: {
            show: true,
            fontSize: 9,
            formatter: (params: { value?: [number, number, number] }) => {
              const count = params.value?.[2] ?? 0
              return count > 0 ? String(count) : ''
            },
          },
          emphasis: { itemStyle: { shadowBlur: 6, shadowColor: 'rgba(0, 0, 0, 0.4)' } },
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
