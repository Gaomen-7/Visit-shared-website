<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  getCarousel,
  getHotArticles,
  getHotDestinations,
  getLatestArticles,
  type HomeCarouselItem,
  type HotDestinationItem,
} from '@/api/home'
import type { ArticleCard as ArticleCardModel } from '@/api/types'
import { showError } from '@/api/http'
import AppHeader from '@/components/AppHeader.vue'
import ArticleCard from '@/components/ArticleCard.vue'
import SafeImage from '@/components/SafeImage.vue'

const router = useRouter()
const keyword = ref('')

const carousel = ref<HomeCarouselItem[]>([])
const hotDestinations = ref<HotDestinationItem[]>([])
const latest = ref<ArticleCardModel[]>([])
const hot = ref<ArticleCardModel[]>([])

const loading = reactive({ carousel: true, destinations: true, latest: true, hot: true })

onMounted(() => {
  void Promise.allSettled([loadCarousel(), loadDestinations(), loadLatest(), loadHot()])
})

async function loadCarousel() {
  try {
    carousel.value = await getCarousel()
  } catch (e) {
    showError(e)
  } finally {
    loading.carousel = false
  }
}

async function loadDestinations() {
  try {
    hotDestinations.value = await getHotDestinations()
  } catch (e) {
    showError(e)
  } finally {
    loading.destinations = false
  }
}

async function loadLatest() {
  try {
    latest.value = await getLatestArticles()
  } catch (e) {
    showError(e)
  } finally {
    loading.latest = false
  }
}

async function loadHot() {
  try {
    hot.value = await getHotArticles()
  } catch (e) {
    showError(e)
  } finally {
    loading.hot = false
  }
}

function search() {
  const kw = keyword.value.trim()
  router.push(kw ? { path: '/articles', query: { keyword: kw } } : { path: '/articles' })
}

/** 轮播按 targetType 路由：ARTICLE → 攻略详情，DESTINATION → 目的地聚合页（方案 §8.4）。 */
function openCarousel(item: HomeCarouselItem) {
  if (item.targetType === 'ARTICLE') {
    router.push(`/article/${item.targetId}`)
  } else {
    router.push(`/destination/${item.targetId}`)
  }
}
</script>

<template>
  <div class="page">
    <AppHeader />

    <section class="hero">
      <h1>发现下一段旅程</h1>
      <p>真实旅行者的攻略分享 —— 按目的地、标签与花费找到适合你的行程。</p>
      <div class="search">
        <el-input
          v-model="keyword"
          size="large"
          maxlength="50"
          clearable
          placeholder="搜索攻略标题或正文关键词，如：海鲜"
          @keyup.enter="search"
        />
        <el-button type="primary" size="large" @click="search">搜索攻略</el-button>
      </div>
    </section>

    <main class="content">
      <section v-loading="loading.carousel" class="block">
        <el-carousel v-if="carousel.length" height="320px" :interval="5000" arrow="hover">
          <el-carousel-item v-for="(item, index) in carousel" :key="`${item.targetType}-${item.targetId}-${index}`">
            <div class="banner" @click="openCarousel(item)">
              <SafeImage :src="item.imgUrl" :alt="`轮播图 ${index + 1}`" />
            </div>
          </el-carousel-item>
        </el-carousel>
        <el-empty v-else-if="!loading.carousel" description="暂无轮播图" :image-size="70" />
        <div v-else class="placeholder" />
      </section>

      <section class="block">
        <div class="block-head">
          <h2>热门目的地</h2>
          <span class="hint">按前台可见攻略数排序</span>
        </div>
        <div v-loading="loading.destinations" class="dest-grid">
          <div
            v-for="dest in hotDestinations"
            :key="dest.id"
            class="dest-item"
            @click="router.push(`/destination/${dest.id}`)"
          >
            <div class="dest-cover">
              <SafeImage :src="dest.coverImg" :alt="dest.name" />
            </div>
            <div class="dest-info">
              <strong>{{ dest.name }}</strong>
              <span>{{ dest.articleCount }} 篇攻略</span>
            </div>
          </div>
          <el-empty
            v-if="!loading.destinations && !hotDestinations.length"
            description="暂无目的地"
            :image-size="70"
            class="span-all"
          />
        </div>
      </section>

      <section class="block">
        <div class="block-head">
          <h2>最新发布</h2>
          <router-link :to="{ path: '/articles', query: { sort: 'latest' } }">查看全部 →</router-link>
        </div>
        <div v-loading="loading.latest">
          <div v-if="latest.length" class="card-grid">
            <ArticleCard v-for="item in latest" :key="item.id" :article="item" />
          </div>
          <el-empty v-else-if="!loading.latest" description="暂无攻略" :image-size="70" />
        </div>
      </section>

      <section class="block">
        <div class="block-head">
          <h2>热门攻略</h2>
          <router-link :to="{ path: '/articles', query: { sort: 'hot' } }">查看全部 →</router-link>
        </div>
        <div v-loading="loading.hot">
          <div v-if="hot.length" class="card-grid">
            <ArticleCard v-for="item in hot" :key="item.id" :article="item" />
          </div>
          <el-empty v-else-if="!loading.hot" description="暂无攻略" :image-size="70" />
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.hero {
  background: linear-gradient(135deg, #409eff 0%, #36cfc9 100%);
  color: #fff;
  text-align: center;
  padding: 56px 24px 48px;
}
.hero h1 {
  margin: 0 0 12px;
  font-size: 34px;
}
.hero p {
  margin: 0 0 24px;
  opacity: 0.92;
}
.search {
  max-width: 640px;
  margin: 0 auto;
  display: flex;
  gap: 10px;
}
.content {
  max-width: 1120px;
  margin: 0 auto;
  padding: 28px 24px 56px;
  display: flex;
  flex-direction: column;
  gap: 28px;
}
.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 14px;
}
.block-head h2 {
  margin: 0;
  font-size: 20px;
  color: #303133;
}
.block-head a {
  color: #409eff;
  text-decoration: none;
  font-size: 14px;
}
.hint {
  font-size: 12px;
  color: #909399;
}
.banner {
  width: 100%;
  height: 100%;
  border-radius: 10px;
  overflow: hidden;
  cursor: pointer;
}
.placeholder {
  height: 320px;
  background: #f0f2f5;
  border-radius: 10px;
}
.dest-grid {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 14px;
  min-height: 80px;
}
.dest-item {
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  overflow: hidden;
  cursor: pointer;
  transition: box-shadow 0.2s;
}
.dest-item:hover {
  box-shadow: 0 6px 18px rgba(64, 158, 255, 0.18);
}
.dest-cover {
  height: 96px;
}
.dest-info {
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.dest-info strong {
  font-size: 15px;
  color: #303133;
}
.dest-info span {
  font-size: 12px;
  color: #909399;
}
.card-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.span-all {
  grid-column: 1 / -1;
}
@media (max-width: 960px) {
  .dest-grid {
    grid-template-columns: repeat(3, 1fr);
  }
  .card-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>