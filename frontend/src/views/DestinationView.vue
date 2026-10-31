<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getDestination, pageDestinationArticles, type DestinationDetail } from '@/api/destination'
import type { ArticleCard, ArticleSort } from '@/api/article'
import { useAuthStore } from '@/stores/auth'
import ArticleCardGrid from '@/components/ArticleCardGrid.vue'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const destinationId = Number(route.params.id)

const destination = ref<DestinationDetail | null>(null)
const notFound = ref(false)
const loading = ref(false)
const records = ref<ArticleCard[]>([])
const total = ref(0)
const sort = ref<ArticleSort>('latest')
const pageNum = ref(1)
const pageSize = ref(10)

onMounted(async () => {
  if (!Number.isInteger(destinationId) || destinationId <= 0) {
    notFound.value = true
    return
  }
  try {
    destination.value = await getDestination(destinationId)
  } catch {
    // 目的地不存在或已逻辑删：与攻略详情一致的统一「内容不存在或不可见」口径。
    notFound.value = true
    return
  }
  await load()
})

async function load() {
  loading.value = true
  try {
    const data = await pageDestinationArticles(destinationId, {
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      sort: sort.value,
    })
    records.value = data.records
    total.value = data.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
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

    <main v-if="notFound" class="content">
      <el-empty description="内容不存在或不可见">
        <router-link to="/articles">
          <el-button type="primary">返回攻略广场</el-button>
        </router-link>
      </el-empty>
    </main>

    <main v-else class="content">
      <section v-if="destination" class="banner">
        <img
          class="banner-img"
          :src="destination.coverImg || coverPlaceholder"
          :alt="destination.name"
        />
        <div class="banner-mask">
          <h1 class="banner-title">{{ destination.name }}</h1>
          <p v-if="destination.intro" class="banner-intro">{{ destination.intro }}</p>
        </div>
      </section>

      <div class="toolbar">
        <div>
          <h2 class="title">{{ destination?.name }} 攻略</h2>
          <p class="subtitle">共 {{ total }} 篇攻略，按{{ sort === 'latest' ? '最新' : '最热' }}排序</p>
        </div>
        <el-radio-group v-model="sort">
          <el-radio-button value="latest">最新</el-radio-button>
          <el-radio-button value="hot">最热</el-radio-button>
        </el-radio-group>
      </div>

      <div v-loading="loading" class="list-area">
        <ArticleCardGrid v-if="records.length" :records="records" />

        <el-empty v-else-if="!loading" description="该目的地暂无攻略">
          <router-link to="/articles">
            <el-button type="primary">去看看其他攻略</el-button>
          </router-link>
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
.banner {
  position: relative;
  height: 240px;
  border-radius: 12px;
  overflow: hidden;
  margin-bottom: 24px;
  background: #eff6ff;
}
.banner-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.banner-mask {
  position: absolute;
  inset: auto 0 0 0;
  padding: 24px 28px;
  color: #fff;
  background: linear-gradient(180deg, rgba(0, 0, 0, 0) 0%, rgba(0, 0, 0, 0.65) 100%);
}
.banner-title {
  margin: 0;
  font-size: 28px;
}
.banner-intro {
  margin: 8px 0 0;
  font-size: 14px;
  line-height: 1.6;
  opacity: 0.92;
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
.list-area {
  min-height: 320px;
}
.pager {
  margin-top: 28px;
  justify-content: center;
}
</style>
