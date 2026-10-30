<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteArticle,
  pageMyArticles,
  updateArticle,
  type MyArticleCard,
} from '@/api/article'
import { useAuthStore } from '@/stores/auth'
import { articleStatusMeta } from '@/constants/article'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const router = useRouter()
const auth = useAuthStore()

const records = ref<MyArticleCard[]>([])
const total = ref(0)
const loading = ref(false)
const statusFilter = ref<number | ''>('')
const pageNum = ref(1)
const pageSize = ref(10)

const statusMeta = articleStatusMeta

const chips = computed(() => [
  { label: '全部', value: '' as const },
  { label: '草稿', value: 0 },
  { label: '待审', value: 1 },
  { label: '通过', value: 2 },
  { label: '驳回', value: 3 },
  { label: '下架', value: 4 },
])

onMounted(load)

watch([statusFilter, pageSize], () => {
  pageNum.value = 1
  load()
})

async function load() {
  loading.value = true
  try {
    const data = await pageMyArticles({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: statusFilter.value === '' ? undefined : statusFilter.value,
    })
    records.value = data.records
    total.value = data.total
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function changePage(next: number) {
  pageNum.value = next
  load()
}

function changeSize(size: number) {
  pageSize.value = size
}

function edit(card: MyArticleCard) {
  router.push(`/article/${card.id}/edit`)
}

function preview(card: MyArticleCard) {
  router.push(`/article/${card.id}`)
}

async function submit(card: MyArticleCard) {
  try {
    await updateArticle(card.id, { action: 'submit', expectedStatus: card.status })
    ElMessage.success('已提交审核')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}

async function remove(card: MyArticleCard) {
  try {
    await ElMessageBox.confirm(
      `删除《${card.title}》后将不可恢复，只能重新发布新攻略。确定删除吗？`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
    await deleteArticle(card.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    if (e instanceof Error) {
      ElMessage.error(e.message)
    }
  }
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
        <router-link to="/articles">攻略广场</router-link>
        <router-link to="/user/articles">我的发布</router-link>
        <el-button link type="primary" @click="logout">退出登录</el-button>
      </nav>
    </header>

    <main class="content">
      <div class="toolbar">
        <div>
          <h2 class="title">我的发布</h2>
          <p class="subtitle">共 {{ total }} 篇，按更新时间倒序</p>
        </div>
        <el-button type="primary" @click="router.push('/article/new')">写攻略</el-button>
      </div>

      <div class="chips">
        <el-radio-group v-model="statusFilter">
          <el-radio-button v-for="chip in chips" :key="String(chip.value)" :value="chip.value">
            {{ chip.label }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <div v-loading="loading" class="list-area">
        <div v-if="records.length" class="cards">
          <article v-for="card in records" :key="card.id" class="card">
            <div class="cover" @click="preview(card)">
              <img :src="card.coverImg || coverPlaceholder" :alt="card.title" />
            </div>
            <div class="card-body">
              <div class="card-head">
                <h3 class="card-title" @click="preview(card)">{{ card.title }}</h3>
                <el-tag :type="statusMeta(card.status).type" size="small">
                  {{ statusMeta(card.status).label }}
                </el-tag>
              </div>
              <p class="update-time">更新于 {{ card.updateTime }}</p>
              <p class="counts">
                <span>浏览 {{ card.viewCount }}</span>
                <span>赞 {{ card.likeCount }}</span>
                <span>藏 {{ card.collectCount }}</span>
                <span>评 {{ card.commentCount }}</span>
              </p>

              <el-alert
                v-if="card.rejectReason && (card.status === 3 || card.status === 4)"
                class="reason"
                type="warning"
                :closable="false"
                :title="card.status === 3 ? '驳回理由' : '下架原因'"
                :description="card.rejectReason"
              />

              <div class="actions">
                <el-button size="small" :disabled="card.status === 1" @click="edit(card)">编辑</el-button>
                <el-button
                  v-if="card.status === 0 || card.status === 3 || card.status === 4"
                  size="small"
                  type="primary"
                  @click="submit(card)"
                >
                  提交审核
                </el-button>
                <el-button size="small" @click="preview(card)">预览</el-button>
                <el-button size="small" type="danger" plain :disabled="card.status === 1" @click="remove(card)">
                  删除
                </el-button>
              </div>
              <p v-if="card.status === 1" class="lock-hint">审核中不可编辑或删除，请等待审核结果。</p>
            </div>
          </article>
        </div>

        <el-empty v-else-if="!loading" description="还没有发布过攻略">
          <el-button type="primary" @click="router.push('/article/new')">去写第一篇</el-button>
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
.chips {
  margin-bottom: 20px;
}
.list-area {
  min-height: 320px;
}
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 20px;
}
.card {
  background: #fff;
  border-radius: 10px;
  overflow: hidden;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
}
.cover {
  height: 160px;
  background: #eff6ff;
  cursor: pointer;
}
.cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.card-body {
  padding: 14px 16px 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.card-title {
  margin: 0;
  font-size: 16px;
  color: #303133;
  line-height: 1.4;
  cursor: pointer;
}
.update-time,
.counts,
.lock-hint {
  margin: 0;
  font-size: 12px;
  color: #909399;
}
.counts {
  display: flex;
  gap: 12px;
}
.reason {
  margin-top: 4px;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
.pager {
  margin-top: 28px;
  justify-content: center;
}
</style>
