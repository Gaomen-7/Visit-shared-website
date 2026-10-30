<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getArticle, type ArticleDetail } from '@/api/article'
import { useAuthStore } from '@/stores/auth'
import { articleStatusLabel } from '@/constants/article'
import coverPlaceholder from '@/assets/cover-placeholder.svg'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const detail = ref<ArticleDetail | null>(null)
const loading = ref(false)
const notFound = ref(false)
const errorMessage = ref('内容不存在或不可见')

const previewTitle = computed(() =>
  detail.value ? `预览视图 · ${articleStatusLabel(detail.value.status)}` : '',
)

onMounted(load)

async function load() {
  const id = Number(route.params.id)
  if (!Number.isInteger(id) || id <= 0) {
    notFound.value = true
    return
  }
  loading.value = true
  try {
    detail.value = await getArticle(id)
  } catch (e) {
    errorMessage.value = (e as Error).message || '内容不存在或不可见'
    notFound.value = true
  } finally {
    loading.value = false
  }
}

function interact(kind: string) {
  if (!auth.isLoggedIn) {
    ElMessage.info('登录后即可参与互动')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  ElMessage.info(`${kind}功能即将上线`)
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

    <main v-loading="loading" class="content">
      <el-result
        v-if="notFound"
        icon="warning"
        title="内容不存在或不可见"
        :sub-title="errorMessage"
      >
        <template #extra>
          <el-button type="primary" @click="router.push('/articles')">返回攻略广场</el-button>
        </template>
      </el-result>

      <article v-else-if="detail" class="detail">
        <el-alert
          v-if="detail.preview"
          class="preview-banner"
          type="warning"
          :closable="false"
          :title="previewTitle"
          :description="
            detail.rejectReason
              ? `理由：${detail.rejectReason}`
              : '这是你的私有预览路径，不计入浏览量，也不会出现在公共列表里。'
          "
        />

        <div class="hero">
          <img :src="detail.coverImg || coverPlaceholder" :alt="detail.title" />
        </div>

        <h1 class="title">{{ detail.title }}</h1>

        <div class="meta">
          <div class="author">
            <el-avatar :size="40" :src="detail.authorAvatar || avatarPlaceholder" />
            <div>
              <div class="author-name">{{ detail.authorNickname ?? '未知作者' }}</div>
              <div class="publish-time">发布于 {{ detail.createTime }}</div>
            </div>
          </div>
          <div class="stats">
            <span>浏览 {{ detail.viewCount }}</span>
            <span v-if="detail.destinationName">目的地：{{ detail.destinationName }}</span>
            <span v-if="detail.days !== null">行程 {{ detail.days }} 天</span>
            <span v-if="detail.cost !== null">人均 ¥{{ detail.cost }}</span>
          </div>
        </div>

        <div v-if="detail.tags.length" class="tags">
          <el-tag v-for="tag in detail.tags" :key="tag.id" type="info" effect="plain">
            {{ tag.name }}
          </el-tag>
        </div>

        <!-- 正文写入时已由服务端做 XSS 白名单过滤（article-authoring 模块），此处只负责渲染。 -->
        <div class="article-content" v-html="detail.content"></div>

        <div class="actions">
          <el-button round @click="interact('点赞')">点赞 {{ detail.likeCount }}</el-button>
          <el-button round @click="interact('收藏')">收藏 {{ detail.collectCount }}</el-button>
          <el-button round @click="interact('评论')">评论 {{ detail.commentCount }}</el-button>
          <el-button
            v-if="auth.user?.userId === detail.authorId"
            round
            type="primary"
            plain
            @click="router.push(`/article/${detail.id}/edit`)"
          >
            编辑攻略
          </el-button>
        </div>
      </article>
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
.content {
  max-width: 860px;
  margin: 28px auto 56px;
  padding: 0 24px;
}
.detail {
  background: #fff;
  border-radius: 12px;
  padding: 24px 32px 40px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.preview-banner {
  margin-bottom: 20px;
}
.hero {
  height: 300px;
  margin: -24px -32px 24px;
  overflow: hidden;
  border-radius: 12px 12px 0 0;
  background: #eff6ff;
}
.hero img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.title {
  margin: 0 0 18px;
  color: #303133;
  font-size: 26px;
  line-height: 1.4;
}
.meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  padding-bottom: 18px;
  border-bottom: 1px solid #ebeef5;
}
.author {
  display: flex;
  align-items: center;
  gap: 12px;
}
.author-name {
  color: #303133;
  font-size: 14px;
}
.publish-time {
  color: #909399;
  font-size: 12px;
  margin-top: 4px;
}
.stats {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  color: #606266;
  font-size: 13px;
}
.tags {
  display: flex;
  gap: 8px;
  margin: 18px 0 0;
}
.article-content {
  margin-top: 24px;
  color: #303133;
  line-height: 1.9;
  font-size: 15px;
  word-break: break-word;
}
.article-content :deep(img) {
  max-width: 100%;
  height: auto;
  display: block;
  margin: 16px auto;
  border-radius: 8px;
}
.article-content :deep(h2),
.article-content :deep(h3) {
  color: #303133;
  margin: 24px 0 10px;
}
.article-content :deep(p) {
  margin: 12px 0;
}
.actions {
  display: flex;
  gap: 12px;
  margin-top: 36px;
  padding-top: 20px;
  border-top: 1px solid #ebeef5;
}
</style>
