<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import {
  getStatsCharts,
  getStatsOverview,
  type AdminStatsCharts,
  type AdminStatsOverview,
} from '@/api/admin'
import { showError } from '@/api/http'
import SafeImage from '@/components/SafeImage.vue'
import { echarts, type ChartInstance } from '@/utils/echarts'
import {
  buildDestinationBarOption,
  buildStatusPieOption,
  buildTagBarOption,
  buildTrendOption,
  hasStatusActivity,
  hasTrendActivity,
} from '@/utils/statsCharts'

const overview = ref<AdminStatsOverview | null>(null)
const chartsData = ref<AdminStatsCharts | null>(null)
const days = ref<7 | 30>(7)
const loading = ref(false)
const chartsLoading = ref(false)
const elapsedMs = ref(0)

const trendEl = ref<HTMLDivElement | null>(null)
const statusEl = ref<HTMLDivElement | null>(null)
const destEl = ref<HTMLDivElement | null>(null)
const tagEl = ref<HTMLDivElement | null>(null)

const instances = new Map<string, ChartInstance>()
let resizeObserver: ResizeObserver | null = null
let disposed = false
let chartsSeq = 0

onMounted(() => {
  initCharts()
  refreshAll()
})

onUnmounted(() => {
  disposed = true
  chartsSeq++
  resizeObserver?.disconnect()
  resizeObserver = null
  window.removeEventListener('resize', resizeAll)
  for (const chart of instances.values()) {
    if (!chart.isDisposed()) {
      chart.dispose()
    }
  }
  instances.clear()
})

function initCharts() {
  const entries: Array<[string, HTMLDivElement | null]> = [
    ['trend', trendEl.value],
    ['status', statusEl.value],
    ['dest', destEl.value],
    ['tag', tagEl.value],
  ]
  for (const [key, el] of entries) {
    if (el) {
      instances.set(key, echarts.init(el))
    }
  }
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => resizeAll())
    for (const el of [trendEl.value, statusEl.value, destEl.value, tagEl.value]) {
      if (el) resizeObserver.observe(el)
    }
  }
  window.addEventListener('resize', resizeAll)
}

function resizeAll() {
  for (const chart of instances.values()) {
    if (!chart.isDisposed()) {
      chart.resize()
    }
  }
}

function renderCharts(data: AdminStatsCharts) {
  instances.get('trend')?.setOption(buildTrendOption(data.trend))
  instances.get('status')?.setOption(buildStatusPieOption(data.articleStatusDistribution))
  instances.get('dest')?.setOption(buildDestinationBarOption(data.destinationRank))
  instances.get('tag')?.setOption(buildTagBarOption(data.tagRank))
}

async function refreshAll() {
  loading.value = true
  const start = performance.now()
  try {
    overview.value = await getStatsOverview()
    elapsedMs.value = Math.round(performance.now() - start)
  } catch (e) {
    showError(e)
  } finally {
    loading.value = false
  }
  await loadCharts(days.value)
}

async function loadCharts(targetDays: 7 | 30) {
  const seq = ++chartsSeq
  chartsLoading.value = true
  try {
    const data = await getStatsCharts(targetDays)
    if (disposed || seq !== chartsSeq) return
    chartsData.value = data
    renderCharts(data)
  } catch (e) {
    if (!disposed) showError(e)
  } finally {
    if (!disposed && seq === chartsSeq) {
      chartsLoading.value = false
    }
  }
}

function changeDays(next: 7 | 30) {
  if (days.value === next && chartsData.value) return
  days.value = next
  loadCharts(next)
}

const STAT_CARDS = [
  { key: 'userCount', label: '用户总数', hint: '全部未删除注册用户（含管理员与禁用账号）' },
  { key: 'articleCount', label: '攻略总数', hint: '未删除全状态攻略（五态管道视角）' },
  { key: 'todayUserCount', label: '今日新增用户', hint: '今日 00:00 起注册的未删除用户' },
  { key: 'todayArticleCount', label: '今日新增攻略', hint: '今日 00:00 起发布的未删除攻略' },
] as const
</script>

<template>
  <div class="dashboard">
    <div class="head" v-loading="loading">
      <div>
        <h2>数据看板</h2>
        <p class="sub">数据口径对齐 GDD FR-BOARD-01 与方案 §十一（P1-2）；概览 <code>GET /api/admin/stats/overview</code>，图表 <code>GET /api/admin/stats/charts</code>。</p>
      </div>
      <div class="head-right">
        <span v-if="overview" class="elapsed">本次刷新耗时 {{ elapsedMs }} ms</span>
        <el-button type="primary" @click="refreshAll">刷新数据</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <el-card v-for="card in STAT_CARDS" :key="card.key" shadow="never" class="stat-card">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value">{{ overview ? overview[card.key] : '-' }}</div>
        <div class="stat-hint">{{ card.hint }}</div>
      </el-card>
    </div>

    <div class="chart-grid" v-loading="chartsLoading">
      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="chart-head">
            <div>
              <div class="card-title">近 {{ days }} 天新增趋势</div>
              <div class="card-sub">未删除用户 / 未删除全状态攻略按自然日统计，缺失日期补 0</div>
            </div>
            <el-button-group class="days-switch">
              <el-button size="small" :type="days === 7 ? 'primary' : 'default'" @click="changeDays(7)">7天</el-button>
              <el-button size="small" :type="days === 30 ? 'primary' : 'default'" @click="changeDays(30)">30天</el-button>
            </el-button-group>
          </div>
        </template>
        <div class="chart-wrap">
          <div ref="trendEl" class="chart-canvas trend-canvas" />
          <div v-if="chartsData && !hasTrendActivity(chartsData.trend)" class="empty-overlay">近 {{ days }} 天暂无新增数据</div>
        </div>
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="card-title">攻略五态分布</div>
          <div class="card-sub">仅统计未删除攻略（草稿 / 待审 / 已通过 / 已驳回 / 已下架）</div>
        </template>
        <div class="chart-wrap">
          <div ref="statusEl" class="chart-canvas status-canvas" />
          <div v-if="chartsData && !hasStatusActivity(chartsData.articleStatusDistribution)" class="empty-overlay">暂无未删除攻略</div>
        </div>
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="card-title">热门目的地排行 TOP 8</div>
          <div class="card-sub">仅计未删目的地下公开可见攻略数（status=2 且未删除），按攻略数 DESC、ID ASC</div>
        </template>
        <div class="chart-wrap">
          <div ref="destEl" class="chart-canvas dest-canvas" />
          <div v-if="chartsData && !chartsData.destinationRank.length" class="empty-overlay">暂无目的地公开攻略数据</div>
        </div>
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="card-title">热门标签使用排行 TOP 10</div>
          <div class="card-sub">仅计未删标签在公开可见攻略上的使用次数，按次数 DESC、ID ASC</div>
        </template>
        <div class="chart-wrap">
          <div ref="tagEl" class="chart-canvas tag-canvas" />
          <div v-if="chartsData && !chartsData.tagRank.length" class="empty-overlay">暂无标签使用数据</div>
        </div>
      </el-card>
    </div>

    <el-card shadow="never">
      <template #header>
        <div class="card-title">热门攻略 TOP10</div>
        <div class="card-sub">仅前台可见攻略（已通过且未删除）；排序：点赞 + 收藏 DESC → 浏览量 DESC → ID DESC</div>
      </template>
      <el-table v-if="overview && overview.hotArticles.length" :data="overview.hotArticles" stripe>
        <el-table-column label="排名" width="70" align="center">
          <template #default="{ $index }">
            <span class="rank" :class="{ top3: $index < 3 }">{{ $index + 1 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="封面" width="96">
          <template #default="{ row }">
            <div class="cover">
              <SafeImage :src="row.coverImg" :alt="row.title" />
            </div>
          </template>
        </el-table-column>
        <el-table-column label="标题" min-width="220">
          <template #default="{ row }">
            <router-link class="title-link" :to="`/article/${row.id}`">{{ row.title }}</router-link>
          </template>
        </el-table-column>
        <el-table-column prop="authorNickname" label="作者" width="120" />
        <el-table-column prop="viewCount" label="浏览量" width="100" align="right" />
        <el-table-column prop="likeCount" label="点赞" width="90" align="right" />
        <el-table-column prop="collectCount" label="收藏" width="90" align="right" />
        <el-table-column label="热度（赞 + 藏）" width="140" align="right">
          <template #default="{ row }">
            <strong>{{ row.likeCount + row.collectCount }}</strong>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else-if="!loading" description="暂无前台可见攻略，无法生成 TOP10" :image-size="70" />
    </el-card>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.head h2 {
  margin: 0 0 6px;
  font-size: 20px;
  color: #303133;
}
.sub {
  margin: 0;
  font-size: 13px;
  color: #909399;
}
.sub code {
  background: #f0f2f5;
  padding: 1px 6px;
  border-radius: 4px;
  color: #606266;
}
.head-right {
  display: flex;
  align-items: center;
  gap: 12px;
  white-space: nowrap;
}
.elapsed {
  font-size: 12px;
  color: #909399;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.stat-card :deep(.el-card__body) {
  padding: 20px 22px;
}
.stat-label {
  font-size: 14px;
  color: #606266;
}
.stat-value {
  font-size: 34px;
  font-weight: 700;
  color: #409eff;
  margin: 8px 0 6px;
  line-height: 1.1;
}
.stat-hint {
  font-size: 12px;
  color: #909399;
}
.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.chart-card :deep(.el-card__header) {
  padding: 14px 20px;
}
.chart-card :deep(.el-card__body) {
  padding: 12px 16px 16px;
}
.chart-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.chart-wrap {
  position: relative;
}
.chart-canvas {
  width: 100%;
  height: 300px;
}
.empty-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.94);
  color: #909399;
  font-size: 14px;
}
.card-title {
  font-weight: 600;
  color: #303133;
}
.card-sub {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}
.cover {
  width: 72px;
  height: 46px;
  border-radius: 6px;
  overflow: hidden;
}
.title-link {
  color: #303133;
  text-decoration: none;
}
.title-link:hover {
  color: #409eff;
}
.rank {
  display: inline-flex;
  width: 24px;
  height: 24px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: #f0f2f5;
  color: #606266;
  font-size: 12px;
}
.rank.top3 {
  background: #fdf6ec;
  color: #e6a23c;
  font-weight: 700;
}
@media (max-width: 1100px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 1000px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
