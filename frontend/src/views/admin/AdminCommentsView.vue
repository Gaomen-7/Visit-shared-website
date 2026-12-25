<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteAdminComment, pageAdminComments, type AdminCommentItem } from '@/api/admin'
import { showError } from '@/api/http'
import { statusMeta } from '@/constants/articleStatus'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import SafeImage from '@/components/SafeImage.vue'

const keyword = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AdminCommentItem[]>([])
const loading = ref(false)
const actingId = ref<number | null>(null)

onMounted(load)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminComments({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: keyword.value.trim() || undefined,
    })
    records.value = data.records
    total.value = data.total
  } catch (e) {
    showError(e)
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  void load()
}

function changePage(page: number) {
  pageNum.value = page
  void load()
}

async function remove(row: AdminCommentItem) {
  try {
    await ElMessageBox.confirm('确定强制删除这条评论吗？删除后前台不再展示，不可恢复。', '强制删除评论', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await deleteAdminComment(row.id)
    ElMessage.success('评论已强制删除')
    if (records.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    await load()
  } catch (e) {
    showError(e)
    await load()
  } finally {
    actingId.value = null
  }
}
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="filter-card">
      <div class="filter-row">
        <el-input
          v-model="keyword"
          class="kw"
          clearable
          maxlength="50"
          placeholder="按评论内容 / 攻略标题关键词查询"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <span class="total">共 {{ total }} 条评论</span>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="评论者" width="150">
          <template #default="{ row }">
            <div class="author">
              <span class="avatar">
                <SafeImage :src="row.authorAvatar" :alt="row.authorNickname || '用户'" :fallback="avatarPlaceholder" round />
              </span>
              <span>{{ row.authorNickname || '匿名用户' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="评论内容" min-width="240">
          <template #default="{ row }">
            <span class="content-text">{{ row.content }}</span>
          </template>
        </el-table-column>
        <el-table-column label="所属攻略" min-width="240">
          <template #default="{ row }">
            <span class="article-title">{{ row.articleTitle || `攻略 #${row.articleId}` }}</span>
            <el-tag v-if="row.articleDeleted === 1" type="danger" size="small" effect="dark" class="mark">已删除</el-tag>
            <el-tag v-if="row.articleStatus !== null" :type="statusMeta(row.articleStatus).type" size="small" class="mark">
              {{ statusMeta(row.articleStatus).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="评论时间" width="160" />
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" size="small" :loading="actingId === row.id" @click="remove(row)">
              强制删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !records.length" description="没有符合条件的评论" :image-size="70" />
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
    </el-card>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.filter-card :deep(.el-card__body) {
  padding: 14px 16px;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.kw {
  width: 280px;
}
.total {
  margin-left: auto;
  font-size: 13px;
  color: #909399;
}
.author {
  display: flex;
  align-items: center;
  gap: 8px;
}
.avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
}
.content-text {
  white-space: pre-wrap;
  word-break: break-word;
}
.article-title {
  color: #303133;
}
.mark {
  margin-left: 6px;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
</style>