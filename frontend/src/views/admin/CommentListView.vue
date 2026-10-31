<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteAdminComment, pageAdminComments, type AdminCommentCard } from '@/api/adminComment'
import { articleStatusMeta } from '@/constants/article'

const filters = reactive<{ keyword: string }>({ keyword: '' })

const records = ref<AdminCommentCard[]>([])
const total = ref(0)
const loading = ref(false)
const pageNum = ref(1)
const pageSize = ref(10)

onMounted(load)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminComments({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: filters.keyword.trim() || undefined,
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
  pageNum.value = 1
  load()
}

function resetFilters() {
  filters.keyword = ''
  search()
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

async function remove(row: AdminCommentCard) {
  try {
    await ElMessageBox.confirm(
      `删除后该评论在前台立即不可见，且《${row.articleTitle ?? '所属攻略'}》的评论数同步 −1。确定删除吗？`,
      '删除违规评论',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteAdminComment(row.id)
    ElMessage.success('评论已删除')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}
</script>

<template>
  <div class="content">
    <div class="toolbar">
      <h2 class="title">评论管理</h2>
      <p class="subtitle">
        巡查社区言论：定位评论所属攻略、删除违规评论。删除为逻辑删——前台立即不可见，所属攻略评论数同步
        −1，行留库供溯源。
      </p>
    </div>

    <el-form class="filters" inline @submit.prevent>
      <el-form-item label="关键词">
        <el-input
          v-model="filters.keyword"
          placeholder="评论内容"
          clearable
          class="keyword"
          @keyup.enter="search"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="records" class="table" stripe>
      <el-table-column prop="content" label="评论内容" min-width="260" show-overflow-tooltip />
      <el-table-column label="评论人" width="160">
        <template #default="{ row }">
          <div class="author-nickname">{{ row.authorNickname ?? '—' }}</div>
          <div class="author-username">{{ row.authorUsername ?? '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="所属攻略" min-width="240">
        <template #default="{ row }">
          <template v-if="row.articleId">
            <!-- 仅前台可见攻略可点进详情；已删 / 非通过态攻略只展示标题与状态，避免必然 404。 -->
            <router-link
              v-if="row.articleDeleted === 0 && row.articleStatus === 2"
              :to="`/article/${row.articleId}`"
              class="article-link"
            >
              {{ row.articleTitle ?? '—' }}
            </router-link>
            <span v-else class="article-link article-link-off">
              {{ row.articleTitle ?? '—' }}
            </span>
            <div class="article-meta">
              <span>#{{ row.articleId }}</span>
              <el-tag v-if="row.articleDeleted === 1" type="info" size="small">已删攻略</el-tag>
            </div>
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="攻略状态" width="100">
        <template #default="{ row }">
          <el-tag
            v-if="row.articleStatus !== null"
            :type="articleStatusMeta(row.articleStatus).type"
            size="small"
          >
            {{ articleStatusMeta(row.articleStatus).label }}
          </el-tag>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="评论状态" width="100">
        <template #default="{ row }">
          <el-tag v-if="row.deleted === 1" type="danger" size="small">已删</el-tag>
          <el-tag v-else type="success" size="small">正常</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="发表时间" width="170" />
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row }">
          <el-button
            size="small"
            type="danger"
            plain
            :disabled="row.deleted === 1"
            @click="remove(row)"
          >
            删除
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
  </div>
</template>

<style scoped>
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
.filters {
  margin-top: 16px;
  padding: 16px 16px 0;
  background: #fff;
  border-radius: 8px;
}
.keyword {
  width: 260px;
}
.table {
  margin-top: 16px;
  background: #fff;
  border-radius: 8px;
}
.author-nickname {
  color: #303133;
}
.author-username {
  color: #909399;
  font-size: 12px;
}
.article-link {
  color: #409eff;
  text-decoration: none;
}
.article-link-off {
  color: #909399;
}
.article-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 2px;
  color: #909399;
  font-size: 12px;
}
.pager {
  margin-top: 24px;
  justify-content: center;
}
</style>
