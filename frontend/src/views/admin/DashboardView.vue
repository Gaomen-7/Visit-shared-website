<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { getAdminOverview, type AdminOverview, type ArticleStatusDistribution } from '@/api/adminDashboard'
import { articleStatusLabel } from '@/constants/article'

const STATUS_ITEMS: Array<{ key: keyof ArticleStatusDistribution; status: number }> = [
  { key: 'draft', status: 0 },
  { key: 'pending', status: 1 },
  { key: 'approved', status: 2 },
  { key: 'rejected', status: 3 },
  { key: 'off', status: 4 },
]

const loading = ref(false)
const overview = ref<AdminOverview | null>(null)
const pieRef = ref<HTMLDivElement | null>(null)
const lineRef = ref<HTMLDivElement | null>(null)

let pieChart: echarts.ECharts | null = null
let lineChart: echarts.ECharts | null = null

onMounted(() => {
  window.addEventListener('resize', resizeCharts)
  void load()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts)
  pieChart?.dispose()
  lineChart?.dispose()
  pieChart = null
  lineChart = null
})

async function load() {
  loading.value = true
  try {
    overview.value = await getAdminOverview()
    await nextTick()
    renderCharts()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function renderCharts() {
  const data = overview.value
  if (!data) {
    return
  }
  if (pieRef.value) {
    pieChart ??= echarts.init(pieRef.value)
    pieChart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}：{c} 篇（{d}%）' },
      legend: { orient: 'vertical', right: 16, top: 'center' },
      series: [
        {
          name: '攻略五态分布',
          type: 'pie',
          radius: ['42%', '68%'],
          center: ['36%', '50%'],
          data: STATUS_ITEMS.map((item) => ({
            name: articleStatusLabel(item.status),
            value: data.statusDistribution[item.key],
          })),
          label: { formatter: '{b}\n{c} 篇' },
        },
      ],
    })
  }
  if (lineRef.value) {
    lineChart ??= echarts.init(lineRef.value)
    lineChart.setOption({
      tooltip: {
        trigger: 'axis',
        formatter: (params: unknown) => {
          const first = Array.isArray(params) ? params[0] : params
          const point = first as { name?: string; value?: number } | undefined
          return `${point?.name ?? ''}<br/>热度分：${point?.value ?? 0}`
        },
      },
      grid: { left: 48, right: 24, top: 32, bottom: 72 },
      xAxis: {
        type: 'category',
        data: data.topArticles.map((item) => item.title),
        axisLabel: {
          interval: 0,
          rotate: 30,
          formatter: (value: string) => (value.length > 8 ? `${value.slice(0, 8)}…` : value),
        },
      },
      yAxis: { type: 'value', name: '热度分' },
      series: [
        {
          name: '热度分',
          type: 'line',
          smooth: true,
          symbolSize: 8,
          data: data.topArticles.map((item) => item.heatScore),
        },
      ],
    })
  }
}

function resizeCharts() {
  pieChart?.resize()
  lineChart?.resize()
}
</script>

<template>
  <div v-loading="loading" class="content">
    <h2 class="title">数据看板</h2>
    <p class="subtitle">
      用户总数含管理员与禁用者；攻略总数为未删除全状态（五态都计）；今日新增按当日零点起；
      热门攻略 TOP10 仅前台可见并按最热公式排序。看板为纯只读聚合。
    </p>

    <template v-if="overview">
      <div class="stat-grid">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">用户总数</div>
          <div class="stat-value">{{ overview.userTotal }}</div>
        </el-card>
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">攻略总数</div>
          <div class="stat-value">{{ overview.articleTotal }}</div>
        </el-card>
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">今日新增用户</div>
          <div class="stat-value">{{ overview.todayNewUsers }}</div>
        </el-card>
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">今日新增攻略</div>
          <div class="stat-value">{{ overview.todayNewArticles }}</div>
        </el-card>
      </div>

      <div class="chart-grid">
        <section class="chart-card">
          <h3 class="chart-title">攻略五态分布</h3>
          <div ref="pieRef" class="chart" />
        </section>
        <section class="chart-card">
          <h3 class="chart-title">热门攻略 TOP10 热度分</h3>
          <div ref="lineRef" class="chart" />
        </section>
      </div>
    </template>

    <el-empty v-else-if="!loading" description="暂无看板数据" />
  </div>
</template>

<style scoped>
.content {
  max-width: 1180px;
  margin: 28px auto 48px;
  padding: 0 24px;
}
.title {
  margin: 0;
  color: #303133;
}
.subtitle {
  margin: 6px 0 0;
  color: #909399;
  font-size: 13px;
  line-height: 1.6;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-top: 16px;
}
.stat-card {
  border-radius: 8px;
}
.stat-label {
  color: #909399;
  font-size: 13px;
}
.stat-value {
  margin-top: 8px;
  color: #303133;
  font-size: 30px;
  font-weight: 700;
  line-height: 1.2;
}
.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-top: 16px;
}
.chart-card {
  background: #fff;
  border-radius: 8px;
  padding: 16px;
}
.chart-title {
  margin: 0 0 8px;
  color: #303133;
  font-size: 15px;
}
.chart {
  height: 320px;
}
@media (max-width: 900px) {
  .stat-grid,
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
