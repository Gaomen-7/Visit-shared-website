<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getAnalysisActiveHour,
  getAnalysisDestinationRank,
  getAnalysisOverview,
  getAnalysisTagCloud,
  getAnalysisTopArticles,
  getAnalysisTrend,
  type AnalysisActiveHour,
  type AnalysisDestinationRank,
  type AnalysisOverview,
  type AnalysisRange,
  type AnalysisTagCloud,
  type AnalysisTopArticles,
  type AnalysisTrend,
} from '@/api/adminAnalysis'
import AnalysisActiveHourHeatmapChart from '@/components/AnalysisActiveHourHeatmapChart.vue'
import AnalysisActiveUsersChart from '@/components/AnalysisActiveUsersChart.vue'
import AnalysisDestinationRankChart from '@/components/AnalysisDestinationRankChart.vue'
import AnalysisStatusPieChart from '@/components/AnalysisStatusPieChart.vue'
import AnalysisTagCloudChart from '@/components/AnalysisTagCloudChart.vue'
import AnalysisTopArticlesChart from '@/components/AnalysisTopArticlesChart.vue'
import AnalysisTrendChart from '@/components/AnalysisTrendChart.vue'
import AnalysisUserStatusPieChart from '@/components/AnalysisUserStatusPieChart.vue'

const range = ref<AnalysisRange>('30d')
const trend = ref<AnalysisTrend | null>(null)
const overview = ref<AnalysisOverview | null>(null)
const topArticles = ref<AnalysisTopArticles | null>(null)
const tagCloud = ref<AnalysisTagCloud | null>(null)
const destinationRank = ref<AnalysisDestinationRank | null>(null)
const activeHour = ref<AnalysisActiveHour | null>(null)
const loading = ref(false)

onMounted(() => {
  void load()
})

/** 切换时间范围后重新取数；各接口独立 GET，前端不合并。 */
async function load() {
  loading.value = true
  try {
    const [nextTrend, nextOverview, nextTopArticles, nextTagCloud, nextDestinationRank, nextActiveHour] =
      await Promise.all([
        getAnalysisTrend(range.value),
        getAnalysisOverview(range.value),
        getAnalysisTopArticles(range.value),
        getAnalysisTagCloud(range.value),
        getAnalysisDestinationRank(range.value),
        getAnalysisActiveHour(range.value),
      ])
    trend.value = nextTrend
    overview.value = nextOverview
    topArticles.value = nextTopArticles
    tagCloud.value = nextTagCloud
    destinationRank.value = nextDestinationRank
    activeHour.value = nextActiveHour
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function handleRangeChange() {
  void load()
}
</script>

<template>
  <div v-loading="loading" class="content">
    <div class="header">
      <h2 class="title">数据分析</h2>
      <el-select v-model="range" class="range-select" @change="handleRangeChange">
        <el-option label="近 7 天" value="7d" />
        <el-option label="近 30 天" value="30d" />
        <el-option label="全部" value="all" />
      </el-select>
    </div>
    <p class="subtitle">
      发布量、注册量与点赞 / 收藏 / 评论趋势按各自 create_time 日期分桶（发布量计未删除全状态，注册量计未删除用户，评论剔除已逻辑删）；
      无数据的天补 0 保持折线连续，「全部」自最早记录所在天起分桶。攻略总数与五态占比、用户状态分布与活跃用户 TOP10、互动率均为全站累计快照，不随时间范围变化；
      攻略口径与数据看板一致。热门 TOP10 仅前台可见、按最热公式排序，并按所选时间范围筛选攻略发布时间。
      活跃度 = 发布攻略数（未删除全状态）+ 点赞数 + 收藏数 + 评论数（剔除已逻辑删）合计，并列按用户 id 升序。
      互动率 =（点赞 + 收藏 + 评论总数）/ 浏览量总数，统计范围为未删除全状态攻略，分母为 0 时记 0。
      内容画像仅统计前台可见攻略：标签词云取自 article_tag ⋈ tag 的分组计数（标签未逻辑删，TOP 30，不做正文分词），
      目的地热度按 destination_id 计数 DESC、并列 id 升序取 TOP 10；两者为累计快照，不随范围变化。
      发布时段热力按 create_time 的「周几 × 小时」7×24 交叉计数，受所选时间范围约束。分析页为纯只读聚合。
    </p>

    <div v-if="overview" class="stat-grid">
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">攻略总数</div>
        <div class="stat-value">{{ overview.articleTotal }}</div>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">互动率</div>
        <div class="stat-value">{{ (overview.interactionRate * 100).toFixed(2) }}%</div>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">标签种类（可见攻略）</div>
        <div class="stat-value">{{ overview.contentProfile.tagCount }}</div>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">覆盖目的地（可见攻略）</div>
        <div class="stat-value">{{ overview.contentProfile.destinationCount }}</div>
      </el-card>
    </div>

    <section v-if="trend" class="chart-card">
      <h3 class="chart-title">攻略发布量趋势</h3>
      <AnalysisTrendChart :trend="trend" />
    </section>

    <div v-if="overview && topArticles" class="chart-grid">
      <section class="chart-card">
        <h3 class="chart-title">攻略五态占比</h3>
        <AnalysisStatusPieChart :overview="overview" />
      </section>
      <section class="chart-card">
        <h3 class="chart-title">热门攻略 TOP10</h3>
        <AnalysisTopArticlesChart :top-articles="topArticles" />
      </section>
    </div>

    <div v-if="overview" class="chart-grid">
      <section class="chart-card">
        <h3 class="chart-title">用户状态分布</h3>
        <AnalysisUserStatusPieChart :overview="overview" />
      </section>
      <section class="chart-card">
        <h3 class="chart-title">活跃用户 TOP10（行为合计）</h3>
        <AnalysisActiveUsersChart :overview="overview" />
      </section>
    </div>

    <section v-if="tagCloud" class="chart-card">
      <h3 class="chart-title">标签词云（可见攻略标签计数 TOP 30）</h3>
      <AnalysisTagCloudChart :tag-cloud="tagCloud" />
    </section>

    <div class="chart-grid">
      <section v-if="destinationRank" class="chart-card">
        <h3 class="chart-title">目的地热度 TOP10</h3>
        <AnalysisDestinationRankChart :destination-rank="destinationRank" />
      </section>
      <section v-if="activeHour" class="chart-card">
        <h3 class="chart-title">发布时段热力（周几 × 小时）</h3>
        <AnalysisActiveHourHeatmapChart :active-hour="activeHour" />
      </section>
    </div>

    <el-empty
      v-if="!loading && !trend && !overview && !topArticles && !tagCloud && !destinationRank && !activeHour"
      description="暂无分析数据"
    />
  </div>
</template>

<style scoped>
.content {
  max-width: 1180px;
  margin: 28px auto 48px;
  padding: 0 24px;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.title {
  margin: 0;
  color: #303133;
}
.range-select {
  width: 140px;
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
.chart-card {
  margin-top: 16px;
  background: #fff;
  border-radius: 8px;
  padding: 16px;
}
.chart-title {
  margin: 0 0 8px;
  color: #303133;
  font-size: 15px;
}
.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-top: 16px;
}
@media (max-width: 900px) {
  .stat-grid,
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
