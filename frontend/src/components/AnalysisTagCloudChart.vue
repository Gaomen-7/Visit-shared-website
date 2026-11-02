<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import 'echarts-wordcloud'
import type { AnalysisTagCloud } from '@/api/adminAnalysis'

const props = defineProps<{ tagCloud: AnalysisTagCloud | null }>()

const PALETTE = ['#2f6f8f', '#3f8c7f', '#c08a3e', '#a05a6e', '#516a9a', '#7a6aa8', '#4f8b56']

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
  () => props.tagCloud,
  () => render(),
)

function render() {
  if (!chartRef.value) {
    return
  }
  const tagCloud = props.tagCloud
  if (!tagCloud || tagCloud.tags.length === 0) {
    chart?.clear()
    return
  }
  chart ??= echarts.init(chartRef.value)
  const option = {
    tooltip: {
      formatter: (params: { name?: string; value?: number }) =>
        `${params.name ?? ''}：${params.value ?? 0} 篇`,
    },
    series: [
      {
        type: 'wordCloud',
        shape: 'circle',
        left: 'center',
        top: 'center',
        width: '90%',
        height: '90%',
        sizeRange: [14, 48],
        rotationRange: [-45, 45],
        rotationStep: 45,
        gridSize: 8,
        drawOutOfBound: false,
        layoutAnimation: true,
        textStyle: {
          fontFamily: 'sans-serif',
          color: (params?: { dataIndex?: number }) =>
            PALETTE[(params?.dataIndex ?? 0) % PALETTE.length],
        },
        emphasis: {
          focus: 'self',
          textStyle: { fontWeight: 'bold' },
        },
        data: tagCloud.tags.map((tag) => ({ name: tag.name, value: tag.value })),
      },
    ],
  }
  chart.setOption(option as unknown as echarts.EChartsOption, true)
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
