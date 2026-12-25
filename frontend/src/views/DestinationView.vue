<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getDestinationArticles, getDestinationDetail, type DestinationDetail } from '@/api/destination'
import type { ArticleCard as ArticleCardModel } from '@/api/types'
import { showError, type ApiError } from '@/api/http'
import AppHeader from '@/components/AppHeader.vue'
import ArticleCard from '@/components/ArticleCard.vue'
import SafeImage from '@/components/SafeImage.vue'

const route = useRoute()
const router = useRouter()
const destinationId = computed(() => Number(route.params.id))

const detail = ref<DestinationDetail | null>(null)
const notFound = ref(false)
const detailLoading = ref(true)

const sort = ref<'latest' | 'hot'>('latest')
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const articles = ref<ArticleCardModel[]>([])
const listLoading = ref(false)

onMounted(() => {
  void loadDetail()
  void loadArticles()
})

watch(
  () => route.params.id,
  () => {
    pageNum.value = 1
    sort.value = 'latest'
    void loadDetail()
    void loadArticles()
  },
)

async function loadDetail() {
  detailLoading.value = true
  notFound.value = false
  detail.value = null
  try {
    detail.value = await getDestinationDetail(destinationId.value)
  } catch (e) {
    if ((e as ApiError).status === 404) {
      notFound.value = true
    } else {
      showError(e)
    }
  } finally {
    detailLoading.value = false
  }
}

async function loadArticles() {
  if (!Number.isFinite(destinationId.value)) {
    notFound.value = true
    return
  }
  listLoading.value = true
  try {
    const data = await getDestinationArticles(destinationId.value, {
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      sort: sort.value,
    })
    articles.value = data.records
    total.value = data.total
  } catch (e) {
    articles.value = []
    total.value = 0
    if ((e as ApiError).status !== 404) {
      showError(e)
    }
  } finally {
    listLoading.value = false
  }
}

function changeSort(value: string | number | boolean | undefined) {
  sort.value = value === 'hot' ? 'hot' : 'latest'
  pageNum.value = 1
  void loadArticles()
}

function changePage(page: number) {
  pageNum.value = page
  void loadArticles()
}
</script>

<template>
  <div class="page">
    <AppHeader />

    <main v-if="notFound" class="content">
      <el-result icon="warning" title="目的地不存在" sub-title="该目的地可能已被删除或从未存在">
        <template #extra>
          <el-button type="primary" @click="router.replace('/')">回到首页</el-button>
        </template>
      </el-result>
    </main>

    <main v-else v-loading="detailLoading" class="content">
      <section v-if="detail" class="hero">
        <div class="hero-cover">
          <SafeImage :src="detail.coverImg" :alt="detail.name" />
        </div>
        <div class="hero-text">
          <h1>{{ detail.name }}</h1>
          <p>{{ detail.intro || '这个目的地还没有简介，先看看旅行者分享的攻略吧。' }}</p>
          <span class="count">共 {{ total }} 篇攻略</span>
        </div>
      </section>

      <section class="list-head">
        <h2>目的地攻略</h2>
        <el-radio-group :model-value="sort" size="small" @change="changeSort">
          <el-radio-button value="latest">最新</el-radio-button>
          <el-radio-button value="hot">最热</el-radio-button>
        </el-radio-group>
      </section>

      <div v-loading="listLoading" class="grid-wrap">
        <div v-if="articles.length" class="grid">
          <ArticleCard v-for="item in articles" :key="item.id" :article="item" />
        </div>
        <el-empty v-else-if="!listLoading" description="该目的地暂无已通过的攻略" />
      </div>

      <div v-if="total > 0" class="pager">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :current-page="pageNum"
          :page-size="pageSize"
          :total="total"
          @current-change="changePage"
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
  gap: 22px;
  min-height: 320px;
}
.hero {
  display: flex;
  gap: 24px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 12px;
  overflow: hidden;
}
.hero-cover {
  width: 420px;
  height: 230px;
  flex-shrink: 0;
}
.hero-text {
  padding: 24px 24px 24px 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.hero-text h1 {
  margin: 0;
  font-size: 28px;
  color: #303133;
}
.hero-text p {
  margin: 0;
  color: #606266;
  line-height: 1.8;
  flex: 1;
}
.count {
  color: #909399;
  font-size: 13px;
}
.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.list-head h2 {
  margin: 0;
  font-size: 20px;
  color: #303133;
}
.grid-wrap {
  min-height: 180px;
}
.grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.pager {
  display: flex;
  justify-content: center;
}
@media (max-width: 960px) {
  .hero {
    flex-direction: column;
  }
  .hero-cover {
    width: 100%;
  }
  .hero-text {
    padding: 0 20px 20px;
  }
  .grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>