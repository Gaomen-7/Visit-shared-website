<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  auditArticle,
  getAdminArticle,
  pageAdminArticles,
  type AdminArticleCard,
  type ArticleDetail,
  type AuditAction,
} from '@/api/article'
import { useAuthStore } from '@/stores/auth'
import { articleStatusMeta } from '@/constants/article'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const router = useRouter()
const auth = useAuthStore()

type AdminTab = 'pending' | 'approved' | 'off'

const activeTab = ref<AdminTab>('pending')
const records = ref<AdminArticleCard[]>([])
const total = ref(0)
const loading = ref(false)
const pageNum = ref(1)
const pageSize = ref(10)

const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<ArticleDetail | null>(null)

const tabStatus: Record<AdminTab, number> = { pending: 1, approved: 2, off: 4 }

onMounted(load)

watch(activeTab, () => {
  pageNum.value = 1
  load()
})

async function load() {
  loading.value = true
  try {
    const data = await pageAdminArticles({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: tabStatus[activeTab.value],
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
  pageNum.value = 1
  load()
}

async function openDetail(row: AdminArticleCard) {
  drawerVisible.value = true
  detailLoading.value = true
  try {
    detail.value = await getAdminArticle(row.id)
  } catch (e) {
    ElMessage.error((e as Error).message)
    drawerVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function approve(row: AdminArticleCard) {
  try {
    await ElMessageBox.confirm(`通过《${row.title}》后，它会立即出现在前台。确定通过吗？`, '审核通过', {
      type: 'success',
      confirmButtonText: '通过',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await runAudit(row, 'approve', null)
}

async function reject(row: AdminArticleCard) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请输入驳回理由（作者可见，用于修改后重新提交）', '驳回', {
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
      inputValidator: (value) => (value && value.trim() ? true : '驳回理由不能为空'),
    })
    reason = result.value.trim()
  } catch {
    return
  }
  await runAudit(row, 'reject', reason)
}

async function takeOff(row: AdminArticleCard) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请输入下架原因（作者可见）', '下架', {
      confirmButtonText: '下架',
      cancelButtonText: '取消',
      inputValidator: (value) => (value && value.trim() ? true : '下架原因不能为空'),
    })
    reason = result.value.trim()
  } catch {
    return
  }
  await runAudit(row, 'off', reason)
}

async function restore(row: AdminArticleCard) {
  try {
    await ElMessageBox.confirm(`恢复《${row.title}》后，它会立即重新出现在前台。确定恢复吗？`, '恢复上架', {
      type: 'success',
      confirmButtonText: '恢复',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await runAudit(row, 'restore', null)
}

async function runAudit(row: AdminArticleCard, action: AuditAction, reason: string | null) {
  try {
    await auditArticle({ id: row.id, action, reason, expectedStatus: row.status })
    ElMessage.success('审核动作已完成')
    drawerVisible.value = false
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}

function logout() {
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <div class="page">
    <header class="header">
      <router-link to="/admin" class="brand">旅游攻略分享网站 · 后台</router-link>
      <nav class="nav">
        <router-link to="/">前台首页</router-link>
        <el-button link type="primary" @click="logout">退出登录</el-button>
      </nav>
    </header>

    <main class="content">
      <div class="toolbar">
        <div>
          <h2 class="title">攻略审核工作台</h2>
          <p class="subtitle">先审后发：通过后前台立即可见，下架后立即不可见。</p>
        </div>
      </div>

      <el-tabs v-model="activeTab" class="tabs">
        <el-tab-pane label="待审" name="pending" />
        <el-tab-pane label="通过" name="approved" />
        <el-tab-pane label="下架" name="off" />
      </el-tabs>

      <el-table v-loading="loading" :data="records" class="table" stripe>
        <el-table-column label="封面" width="96">
          <template #default="{ row }">
            <img class="thumb" :src="row.coverImg || coverPlaceholder" :alt="row.title" />
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="220" />
        <el-table-column prop="authorNickname" label="作者" width="120" />
        <el-table-column prop="destinationName" label="目的地" width="110">
          <template #default="{ row }">{{ row.destinationName ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="articleStatusMeta(row.status).type" size="small">
              {{ articleStatusMeta(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="170" />
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openDetail(row)">查看</el-button>
            <template v-if="row.status === 1">
              <el-button size="small" type="success" @click="approve(row)">通过</el-button>
              <el-button size="small" type="danger" plain @click="reject(row)">驳回</el-button>
            </template>
            <el-button v-else-if="row.status === 2" size="small" type="warning" @click="takeOff(row)">
              下架
            </el-button>
            <el-button v-else-if="row.status === 4" size="small" type="success" @click="restore(row)">
              恢复
            </el-button>
          </template>
        </el-table-column>
      </el-table>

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

    <el-drawer v-model="drawerVisible" title="攻略内容" size="560px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="drawer-head">
            <h3 class="drawer-title">{{ detail.title }}</h3>
            <el-tag :type="articleStatusMeta(detail.status).type" size="small">
              {{ articleStatusMeta(detail.status).label }}
            </el-tag>
          </div>
          <p class="drawer-meta">
            作者：{{ detail.authorNickname ?? '—' }} · 发布于 {{ detail.createTime }}
          </p>
          <p class="drawer-meta">
            目的地：{{ detail.destinationName ?? '—' }} · 行程 {{ detail.days ?? '—' }} 天 · 人均
            ¥{{ detail.cost ?? '—' }}
          </p>
          <img class="drawer-cover" :src="detail.coverImg || coverPlaceholder" :alt="detail.title" />
          <el-alert
            v-if="detail.rejectReason"
            class="drawer-reason"
            type="warning"
            :closable="false"
            title="理由留痕"
            :description="detail.rejectReason"
          />
          <div class="tags">
            <el-tag v-for="tag in detail.tags" :key="tag.id" type="info" effect="plain">{{ tag.name }}</el-tag>
          </div>
          <div class="article-content" v-html="detail.content"></div>
        </template>
      </div>
    </el-drawer>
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
  max-width: 1180px;
  margin: 28px auto 48px;
  padding: 0 24px;
}
.toolbar {
  margin-bottom: 8px;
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
.tabs {
  margin-top: 12px;
}
.table {
  background: #fff;
  border-radius: 8px;
}
.thumb {
  width: 64px;
  height: 44px;
  object-fit: cover;
  border-radius: 4px;
  background: #eff6ff;
  display: block;
}
.pager {
  margin-top: 24px;
  justify-content: center;
}
.drawer-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.drawer-title {
  margin: 0;
  color: #303133;
  font-size: 18px;
}
.drawer-meta {
  margin: 8px 0 0;
  color: #909399;
  font-size: 12px;
}
.drawer-cover {
  width: 100%;
  height: 200px;
  object-fit: cover;
  border-radius: 8px;
  margin-top: 16px;
  background: #eff6ff;
}
.drawer-reason {
  margin-top: 16px;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
}
.article-content {
  margin-top: 16px;
  color: #303133;
  line-height: 1.9;
  font-size: 14px;
  word-break: break-word;
}
.article-content :deep(img) {
  max-width: 100%;
  height: auto;
  display: block;
  margin: 12px auto;
  border-radius: 8px;
}
</style>
