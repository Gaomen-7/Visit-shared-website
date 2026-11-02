<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import type { ArticleCard } from '@/api/article'
import {
  listHomeCarousels,
  listHotArticles,
  listHotDestinations,
  listLatestArticles,
  listRecommendArticles,
  type HomeCarousel,
  type HomeDestination,
} from '@/api/home'
import ArticleCardGrid from '@/components/ArticleCardGrid.vue'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const auth = useAuthStore()
const router = useRouter()
const displayName = computed(() => auth.user?.nickname ?? '游客')

const carousels = ref<HomeCarousel[]>([])
const hotArticles = ref<ArticleCard[]>([])
const latestArticles = ref<ArticleCard[]>([])
const hotDestinations = ref<HomeDestination[]>([])
const recommendArticles = ref<ArticleCard[]>([])
const keyword = ref('')

onMounted(async () => {
  // 四区块各自容错：任一取数失败只让对应区块为空，不拖垮首页其余内容。
  const [carouselData, hotData, latestData, destinationData] = await Promise.all([
    listHomeCarousels().catch(() => [] as HomeCarousel[]),
    listHotArticles().catch(() => [] as ArticleCard[]),
    listLatestArticles().catch(() => [] as ArticleCard[]),
    listHotDestinations().catch(() => [] as HomeDestination[]),
  ])
  carousels.value = carouselData
  hotArticles.value = hotData
  latestArticles.value = latestData
  hotDestinations.value = destinationData

  // 猜你喜欢只对已登录用户取数：游客根本不发起该请求（不进上面的 Promise 链）；
  // 请求失败时该区块为空，其余区块不受影响（沿用逐区块容错）。
  if (auth.isLoggedIn) {
    recommendArticles.value = await listRecommendArticles().catch(() => [] as ArticleCard[])
  }
})

/** 搜索框提交：跳转攻略列表并把关键词作为查询参数带上。 */
function search() {
  const trimmed = keyword.value.trim()
  router.push({ path: '/articles', query: trimmed ? { keyword: trimmed } : {} })
}

/** 轮播点击按 targetType 跳转：目标下架/删除由落点页统一 404 口径兜底。 */
function openCarousel(item: HomeCarousel) {
  if (item.targetType === 'ARTICLE') {
    router.push(`/article/${item.targetId}`)
    return
  }
  router.push(`/destination/${item.targetId}`)
}

function logout() {
  // 登录态变了，推荐内容就该跟着变：清掉已渲染的推荐，避免下一个游客看到上一个用户的推荐。
  recommendArticles.value = []
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <div class="page">
    <header class="header">
      <router-link to="/" class="brand">旅游攻略分享网站</router-link>
      <nav class="nav">
        <router-link to="/articles">攻略广场</router-link>
        <template v-if="auth.isLoggedIn">
          <span class="hello">你好，{{ displayName }}</span>
          <router-link to="/article/new">写攻略</router-link>
          <router-link to="/user/articles">我的发布</router-link>
          <router-link to="/user/profile">个人中心</router-link>
          <router-link v-if="auth.role === 'ADMIN'" to="/admin">后台</router-link>
          <el-button link type="primary" @click="logout">退出登录</el-button>
        </template>
        <template v-else>
          <router-link to="/login">登录</router-link>
          <router-link to="/register">注册</router-link>
        </template>
      </nav>
    </header>

    <main class="content">
      <section class="intro">
        <h1>发现下一段旅程</h1>
        <p>浏览站内真实攻略，也可以直接搜索你想去的地方或玩法。</p>
        <div class="search">
          <el-input
            v-model="keyword"
            class="search-input"
            placeholder="搜索攻略标题或正文"
            maxlength="50"
            clearable
            @keyup.enter="search"
          />
          <el-button type="primary" @click="search">搜索</el-button>
        </div>
      </section>

      <section v-if="carousels.length" class="banner">
        <el-carousel height="320px" :interval="4000" indicator-position="outside">
          <el-carousel-item
            v-for="(item, index) in carousels"
            :key="`${item.targetType}-${item.targetId}-${index}`"
          >
            <div class="slide" @click="openCarousel(item)">
              <img class="slide-img" :src="item.imgUrl || coverPlaceholder" alt="首页轮播图" />
            </div>
          </el-carousel-item>
        </el-carousel>
      </section>

      <section v-if="hotArticles.length" class="block">
        <div class="block-head">
          <h2>热门攻略</h2>
          <router-link class="more" to="/articles">查看更多</router-link>
        </div>
        <ArticleCardGrid :records="hotArticles" />
      </section>

      <section v-if="recommendArticles.length" class="block">
        <div class="block-head">
          <h2>猜你喜欢</h2>
        </div>
        <ArticleCardGrid :records="recommendArticles" />
      </section>

      <section v-if="latestArticles.length" class="block">
        <div class="block-head">
          <h2>最新发布</h2>
          <router-link class="more" to="/articles">查看更多</router-link>
        </div>
        <ArticleCardGrid :records="latestArticles" />
      </section>

      <section v-if="hotDestinations.length" class="block">
        <div class="block-head">
          <h2>热门目的地</h2>
        </div>
        <div class="destinations">
          <router-link
            v-for="item in hotDestinations"
            :key="item.id"
            :to="`/destination/${item.id}`"
            class="destination-chip"
          >
            <span class="destination-name">{{ item.name }}</span>
            <span class="destination-count">{{ item.articleCount }} 篇</span>
          </router-link>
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
.intro {
  text-align: center;
  padding: 24px 0 28px;
}
.intro h1 {
  margin: 0 0 12px;
  font-size: 32px;
  color: #303133;
}
.intro p {
  margin: 0 0 20px;
  color: #606266;
}
.search {
  display: flex;
  justify-content: center;
  gap: 12px;
}
.search-input {
  max-width: 480px;
}
.banner {
  margin-bottom: 32px;
  border-radius: 12px;
  overflow: hidden;
  background: #eff6ff;
}
.slide {
  width: 100%;
  height: 100%;
  cursor: pointer;
}
.slide-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.block {
  margin-bottom: 36px;
}
.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.block-head h2 {
  margin: 0;
  font-size: 20px;
  color: #303133;
}
.more {
  color: #409eff;
  font-size: 13px;
  text-decoration: none;
}
.destinations {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.destination-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid #ebeef5;
  color: #303133;
  font-size: 14px;
  text-decoration: none;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.destination-chip:hover {
  border-color: #409eff;
  box-shadow: 0 6px 16px rgba(64, 158, 255, 0.15);
}
.destination-count {
  color: #909399;
  font-size: 12px;
}
</style>
