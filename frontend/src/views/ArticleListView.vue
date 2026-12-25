<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pageArticles } from '@/api/article'
import { listDestinationOptions, type DestinationOption } from '@/api/destination'
import { listTagOptions, type TagOption } from '@/api/tag'
import { showError } from '@/api/http'
import type { ArticleListItem } from '@/api/types'
import AppHeader from '@/components/AppHeader.vue'
import SafeImage from '@/components/SafeImage.vue'

const route = useRoute()
const router = useRouter()

const destinationOptions = ref<DestinationOption[]>([])
const tagOptions = ref<TagOption[]>([])

const filters = reactive({
  keyword: '',
  destinationId: null as number | null,
  tagId: null as number | null,
  minCost: null as number | null,
  maxCost: null as number | null,
  sort: 'latest' as 'latest' | 'hot',
})

const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<ArticleListItem[]>([])
const loading = ref(false)

onMounted(async () => {
  readQuery()
  void Promise.allSettled([loadOptions(), load()])
})

watch(
  () => route.query,
  () => {
    readQuery()
    void load()
  },
)

function toNumber(value: unknown): number | null {
  if (typeof value !== 'string' || value.trim() === '') return null
  const n = Number(value)
  return Number.isFinite(n) ? n : null
}

function readQuery() {
  const q = route.query
  filters.keyword = typeof q.keyword === 'string' ? q.keyword : ''
  filters.destinationId = toNumber(q.destinationId)
  filters.tagId = toNumber(q.tagId)
  filters.minCost = toNumber(q.minCost)
  filters.maxCost = toNumber(q.maxCost)
  filters.sort = q.sort === 'hot' ? 'hot' : 'latest'
  pageNum.value = toNumber(q.pageNum) ?? 1
}

async function loadOptions() {
  try {
    const [destinations, tags] = await Promise.all([listDestinationOptions(), listTagOptions()])
    destinationOptions.value = destinations
    tagOptions.value = tags
  } catch (e) {
    showError(e)
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageArticles({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      sort: filters.sort,
      keyword: filters.keyword.trim() ? filters.keyword.trim().slice(0, 50) : undefined,
      destinationId: filters.destinationId ?? undefined,
      tagId: filters.tagId ?? undefined,
      minCost: filters.minCost ?? undefined,
      maxCost: filters.maxCost ?? undefined,
    })
    records.value = data.records
    total.value = data.total
  } catch (e) {
    showError(e)
  } finally {
    loading.value = false
  }
}

function buildQuery(page: number): LocationQueryRaw {
  const q: LocationQueryRaw = {}
  const kw = filters.keyword.trim()
  if (kw) q.keyword = kw.slice(0, 50)
  if (filters.destinationId !== null) q.destinationId = String(filters.destinationId)
  if (filters.tagId !== null) q.tagId = String(filters.tagId)
  if (filters.minCost !== null) q.minCost = String(filters.minCost)
  if (filters.maxCost !== null) q.maxCost = String(filters.maxCost)
  if (filters.sort === 'hot') q.sort = 'hot'
  if (page > 1) q.pageNum = String(page)
  return q
}

function applyPage(page: number) {
  if (filters.minCost !== null && filters.maxCost !== null && filters.minCost > filters.maxCost) {
    ElMessage.warning('最低花费不能大于最高花费')
    return
  }
  void router.push({ path: '/articles', query: buildQuery(page) })
}

function reset() {
  filters.keyword = ''
  filters.destinationId = null
  filters.tagId = null
  filters.minCost = null
  filters.maxCost = null
  filters.sort = 'latest'
  void router.push({ path: '/articles' })
}

function onSortChange(sort: string | number | boolean | undefined) {
  filters.sort = sort === 'hot' ? 'hot' : 'latest'
  applyPage(1)
}
</script>

<template>
  <div class="page">
    <AppHeader />

    <main class="content">
      <el-card class="filter-card" shadow="never">
        <div class="filter-row">
          <el-input
            v-model="filters.keyword"
            class="kw"
            maxlength="50"
            clearable
            placeholder="关键词（匹配标题与正文纯文本）"
            @keyup.enter="applyPage(1)"
          />
          <el-select v-model="filters.destinationId" class="sel" clearable placeholder="目的地">
            <el-option v-for="d in destinationOptions" :key="d.id" :label="d.name" :value="d.id" />
          </el-select>
          <el-select v-model="filters.tagId" class="sel" clearable placeholder="标签（单选）">
            <el-option v-for="t in tagOptions" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
          <el-input-number
            v-model="filters.minCost"
            class="num"
            :min="0"
            :max="999999"
            :controls="false"
            placeholder="最低花费"
          />
          <span class="dash">—</span>
          <el-input-number
            v-model="filters.maxCost"
            class="num"
            :min="0"
            :max="999999"
            :controls="false"
            placeholder="最高花费"
          />
          <el-button type="primary" @click="applyPage(1)">筛选</el-button>
          <el-button @click="reset">重置</el-button>
        </div>
        <div class="sort-row">
          <span>排序：</span>
          <el-radio-group :model-value="filters.sort" size="small" @change="onSortChange">
            <el-radio-button value="latest">最新</el-radio-button>
            <el-radio-button value="hot">最热</el-radio-button>
          </el-radio-group>
          <span class="total">共 {{ total }} 篇攻略</span>
        </div>
      </el-card>

      <div v-loading="loading" class="list">
        <div v-for="item in records" :key="item.id" class="row" @click="router.push(`/article/${item.id}`)">
          <div class="cover">
            <SafeImage :src="item.coverImg" :alt="item.title" />
          </div>
          <div class="info">
            <h3>{{ item.title }}</h3>
            <p class="summary">
              作者：{{ item.authorNickname || '匿名' }}
              <template v-if="item.destinationName"> · 目的地：{{ item.destinationName }}</template>
              <template v-if="item.days !== null"> · {{ item.days }} 天</template>
              <template v-if="item.cost !== null"> · ¥{{ item.cost }} / 人</template>
              · {{ item.createTime }}
            </p>
            <div class="tags">
              <el-tag v-for="tag in item.tags" :key="tag.id" size="small" type="info" effect="plain">
                {{ tag.name }}
              </el-tag>
            </div>
          </div>
          <div class="stats">
            <span>浏览 {{ item.viewCount }}</span>
            <span>点赞 {{ item.likeCount }}</span>
            <span>收藏 {{ item.collectCount }}</span>
            <span>评论 {{ item.commentCount }}</span>
          </div>
        </div>
        <el-empty v-if="!loading && !records.length" description="没有符合条件的攻略" />
      </div>

      <div v-if="total > 0" class="pager">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :current-page="pageNum"
          :page-size="pageSize"
          :total="total"
          @current-change="applyPage"
        />
      </div>
    </main>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.content {
  max-width: 1120px;
  margin: 0 auto;
  padding: 24px 24px 56px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.filter-card :deep(.el-card__body) {
  padding: 16px 18px;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.kw {
  width: 260px;
}
.sel {
  width: 150px;
}
.num {
  width: 110px;
}
.dash {
  color: #909399;
}
.sort-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  font-size: 14px;
  color: #606266;
}
.total {
  margin-left: auto;
  color: #909399;
  font-size: 13px;
}
.list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 160px;
}
.row {
  display: flex;
  gap: 18px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  padding: 14px;
  cursor: pointer;
  transition: box-shadow 0.2s;
}
.row:hover {
  box-shadow: 0 6px 18px rgba(64, 158, 255, 0.15);
}
.cover {
  width: 210px;
  height: 132px;
  flex-shrink: 0;
  border-radius: 8px;
  overflow: hidden;
}
.info {
  flex: 1;
  min-width: 0;
}
.info h3 {
  margin: 2px 0 8px;
  font-size: 17px;
  color: #303133;
}
.summary {
  margin: 0 0 10px;
  font-size: 13px;
  color: #909399;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.stats {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
  font-size: 13px;
  color: #606266;
  white-space: nowrap;
}
.pager {
  display: flex;
  justify-content: center;
}
</style>