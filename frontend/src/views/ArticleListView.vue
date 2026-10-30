<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pageArticles, type ArticleCard, type ArticleSort } from '@/api/article'
import { listDestinations, type DestinationOption } from '@/api/destination'
import { listTags, type TagOption } from '@/api/tag'
import { useAuthStore } from '@/stores/auth'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const router = useRouter()
const auth = useAuthStore()

const records = ref<ArticleCard[]>([])
const total = ref(0)
const loading = ref(false)
const sort = ref<ArticleSort>('latest')
const pageNum = ref(1)
const pageSize = ref(10)

const destinations = ref<DestinationOption[]>([])
const tags = ref<TagOption[]>([])

const filters = reactive({
  keyword: '',
  destinationId: undefined as number | undefined,
  tagId: undefined as number | undefined,
  costMin: undefined as number | undefined,
  costMax: undefined as number | undefined,
})

onMounted(async () => {
  await Promise.all([loadOptions(), load()])
})

async function loadOptions() {
  try {
    const [destinationList, tagList] = await Promise.all([listDestinations(), listTags()])
    destinations.value = destinationList
    tags.value = tagList
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageArticles({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      sort: sort.value,
      keyword: filters.keyword.trim() || undefined,
      destinationId: filters.destinationId,
      tagId: filters.tagId,
      costMin: filters.costMin,
      costMax: filters.costMax,
    })
    records.value = data.records
    total.value = data.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function search() {
  if (
    filters.costMin !== undefined &&
    filters.costMax !== undefined &&
    filters.costMin > filters.costMax
  ) {
    ElMessage.error('花费下限不能大于上限')
    return
  }
  pageNum.value = 1
  load()
}

function resetFilters() {
  filters.keyword = ''
  filters.destinationId = undefined
  filters.tagId = undefined
  filters.costMin = undefined
  filters.costMax = undefined
  pageNum.value = 1
  load()
}

watch(sort, () => {
  pageNum.value = 1
  load()
})

function changePage(next: number) {
  pageNum.value = next
  load()
}

function changeSize(size: number) {
  pageSize.value = size
  pageNum.value = 1
  load()
}

function openArticle(id: number) {
  router.push(`/article/${id}`)
}

function logout() {
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <div class="page">
    <header class="header">
      <router-link to="/" class="brand">旅游攻略分享网站</router-link>
      <nav class="nav">
        <router-link to="/">首页</router-link>
        <router-link to="/articles">攻略广场</router-link>
        <template v-if="auth.isLoggedIn">
          <span class="hello">你好，{{ auth.user?.nickname ?? '旅行者' }}</span>
          <router-link to="/article/new">写攻略</router-link>
          <router-link to="/user/articles">我的发布</router-link>
          <router-link to="/user/profile">个人中心</router-link>
          <el-button link type="primary" @click="logout">退出登录</el-button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link to="/register">注册</router-link>
        </template>
      </nav>
    </header>

    <main class="content">
      <div class="toolbar">
        <div>
          <h2 class="title">攻略广场</h2>
          <p class="subtitle">共 {{ total }} 篇攻略，按{{ sort === 'latest' ? '最新' : '最热' }}排序</p>
        </div>
        <el-radio-group v-model="sort">
          <el-radio-button value="latest">最新</el-radio-button>
          <el-radio-button value="hot">最热</el-radio-button>
        </el-radio-group>
      </div>

      <el-card class="filter-card" shadow="never">
        <div class="filters">
          <el-input
            v-model="filters.keyword"
            class="filter-keyword"
            placeholder="搜索标题或正文，最多 50 字"
            maxlength="50"
            clearable
            @keyup.enter="search"
          />
          <el-select v-model="filters.destinationId" class="filter-item" placeholder="目的地" clearable>
            <el-option v-for="item in destinations" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
          <el-select v-model="filters.tagId" class="filter-item" placeholder="标签" clearable>
            <el-option v-for="item in tags" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
          <el-input-number
            v-model="filters.costMin"
            class="filter-cost"
            :min="0"
            :max="999999"
            :controls="false"
            placeholder="花费下限"
          />
          <span class="dash">-</span>
          <el-input-number
            v-model="filters.costMax"
            class="filter-cost"
            :min="0"
            :max="999999"
            :controls="false"
            placeholder="花费上限"
          />
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </el-card>

      <div v-loading="loading" class="list-area">
        <div v-if="records.length" class="cards">
          <article v-for="card in records" :key="card.id" class="card" @click="openArticle(card.id)">
            <div class="cover">
              <img :src="card.coverImg || coverPlaceholder" :alt="card.title" />
            </div>
            <div class="card-body">
              <h3 class="card-title">{{ card.title }}</h3>
              <p class="author">{{ card.authorNickname }} · {{ card.createTime }}</p>
              <p class="summary">
                <span v-if="card.days !== null">{{ card.days }} 天</span>
                <span v-if="card.cost !== null">人均 ¥{{ card.cost }}</span>
              </p>
              <p class="counts">
                <span>浏览 {{ card.viewCount }}</span>
                <span>赞 {{ card.likeCount }}</span>
                <span>藏 {{ card.collectCount }}</span>
                <span>评 {{ card.commentCount }}</span>
              </p>
            </div>
          </article>
        </div>

        <el-empty v-else-if="!loading" description="没有找到符合条件的攻略">
          <el-button type="primary" @click="resetFilters">清空筛选条件</el-button>
        </el-empty>
      </div>

      <el-pagination
        v-if="total > 0"
        class="pager"
        layout="total, sizes, prev, pager, next"
        :total="total"
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        @current-change="changePage"
        @size-change="changeSize"
      />
    </main>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 32px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}
.brand {
  font-weight: 700;
  font-size: 18px;
  color: #303133;
  text-decoration: none;
}
.nav {
  display: flex;
  align-items: center;
  gap: 16px;
  font-size: 14px;
}
.nav a {
  color: #409eff;
  text-decoration: none;
}
.hello {
  color: #909399;
}
.content {
  max-width: 1120px;
  margin: 28px auto 48px;
  padding: 0 24px;
}
.toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 16px;
}
.title {
  margin: 0;
  color: #303133;
}
.subtitle {
  margin: 6px 0 0;
  color: #909399;
  font-size: 13px;
}
.filter-card {
  margin-bottom: 20px;
}
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.filter-keyword {
  width: 280px;
}
.filter-item {
  width: 150px;
}
.filter-cost {
  width: 120px;
}
.dash {
  color: #909399;
}
.list-area {
  min-height: 320px;
}
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 20px;
}
.card {
  background: #fff;
  border-radius: 10px;
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
}
.card:hover {
  transform: translateY(-3px);
  box-shadow: 0 10px 24px rgba(64, 158, 255, 0.18);
}
.cover {
  height: 150px;
  background: #eff6ff;
}
.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.card-body {
  padding: 14px 16px 16px;
}
.card-title {
  margin: 0 0 8px;
  font-size: 16px;
  color: #303133;
  line-height: 1.4;
}
.author,
.summary,
.counts {
  margin: 6px 0 0;
  font-size: 12px;
  color: #909399;
}
.summary {
  color: #606266;
  display: flex;
  gap: 12px;
}
.counts {
  display: flex;
  gap: 12px;
}
.pager {
  margin-top: 28px;
  justify-content: center;
}
</style>
