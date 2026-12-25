<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { getStatsOverview, type AdminStatsOverview } from '@/api/admin'
import { showError } from '@/api/http'
import SafeImage from '@/components/SafeImage.vue'

const overview = ref<AdminStatsOverview | null>(null)
const loading = ref(false)
const elapsedMs = ref(0)

onMounted(load)

async function load() {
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
}

const STAT_CARDS = [
  { key: 'userCount', label: '用户总数', hint: '全部未删除注册用户（含管理员与禁用账号）' },
  { key: 'articleCount', label: '攻略总数', hint: '未删除全状态攻略（五态管道视角）' },
  { key: 'todayUserCount', label: '今日新增用户', hint: '今日 00:00 起注册的未删除用户' },
  { key: 'todayArticleCount', label: '今日新增攻略', hint: '今日 00:00 起发布的未删除攻略' },
] as const
</script>

<template>
  <div class="dashboard" v-loading="loading">
    <div class="head">
      <div>
        <h2>数据看板</h2>
        <p class="sub">数据口径对齐 GDD FR-BOARD-01；刷新接口 <code>GET /api/admin/stats/overview</code>，聚合均在库内 SQL 完成。</p>
      </div>
      <div class="head-right">
        <span v-if="overview" class="elapsed">本次刷新耗时 {{ elapsedMs }} ms</span>
        <el-button type="primary" @click="load">刷新数据</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <el-card v-for="card in STAT_CARDS" :key="card.key" shadow="never" class="stat-card">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value">{{ overview ? overview[card.key] : '-' }}</div>
        <div class="stat-hint">{{ card.hint }}</div>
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
@media (max-width: 1000px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>