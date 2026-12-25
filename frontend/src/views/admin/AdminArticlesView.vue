<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  auditArticle,
  getAdminArticleDetail,
  offShelfArticle,
  pageAdminArticles,
  restoreArticle,
  type AdminArticleItem,
} from '@/api/admin'
import { listDestinationOptions, type DestinationOption } from '@/api/destination'
import { showError } from '@/api/http'
import type { ArticleDetail } from '@/api/types'
import { ARTICLE_STATUS_OPTIONS, statusMeta } from '@/constants/articleStatus'
import SafeImage from '@/components/SafeImage.vue'

const destinationOptions = ref<DestinationOption[]>([])

const filters = reactive({
  status: null as number | null,
  keyword: '',
  destinationId: null as number | null,
})
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AdminArticleItem[]>([])
const loading = ref(false)
const actingId = ref<number | null>(null)

const previewVisible = ref(false)
const previewLoading = ref(false)
const previewDetail = ref<ArticleDetail | null>(null)
const previewTitle = ref('')

onMounted(async () => {
  try {
    destinationOptions.value = await listDestinationOptions()
  } catch (e) {
    showError(e)
  }
  await load()
})

async function load() {
  loading.value = true
  try {
    const data = await pageAdminArticles({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: filters.status ?? undefined,
      keyword: filters.keyword.trim() ? filters.keyword.trim().slice(0, 50) : undefined,
      destinationId: filters.destinationId ?? undefined,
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

function reset() {
  filters.status = null
  filters.keyword = ''
  filters.destinationId = null
  pageNum.value = 1
  void load()
}

function changePage(page: number) {
  pageNum.value = page
  void load()
}

async function openPreview(row: AdminArticleItem) {
  previewTitle.value = row.title
  previewVisible.value = true
  previewLoading.value = true
  previewDetail.value = null
  try {
    // 后台详情不累加浏览量（FR-AUDIT-01 / T5 契约）
    previewDetail.value = await getAdminArticleDetail(row.id)
  } catch (e) {
    showError(e)
  } finally {
    previewLoading.value = false
  }
}

async function approve(row: AdminArticleItem) {
  try {
    await ElMessageBox.confirm(`确定通过攻略《${row.title}》的审核吗？通过后前台立即可见。`, '审核通过', {
      type: 'info',
      confirmButtonText: '通过',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await auditArticle(row.id, 'APPROVE')
    ElMessage.success('已审核通过')
    await load()
  } catch (e) {
    showError(e)
    await load()
  } finally {
    actingId.value = null
  }
}

async function promptReason(title: string, message: string): Promise<string | null> {
  try {
    const result = (await ElMessageBox.prompt(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputPlaceholder: '请输入 1–500 个字符的原因，将展示给作者',
      inputValidator: (value: string) => {
        const text = (value ?? '').trim()
        if (!text) return '原因不能为空'
        if (Array.from(text).length > 500) return '原因需为 1-500 个字符'
        return true
      },
    })) as { value?: string }
    return (result.value ?? '').trim()
  } catch {
    return null
  }
}

async function reject(row: AdminArticleItem) {
  const reason = await promptReason(`驳回攻略：${row.title}`, '请输入驳回理由（必填，1–500 字）')
  if (reason === null) return
  actingId.value = row.id
  try {
    await auditArticle(row.id, 'REJECT', reason)
    ElMessage.success('已驳回，理由已通知作者展示')
    await load()
  } catch (e) {
    showError(e)
    await load()
  } finally {
    actingId.value = null
  }
}

async function offShelf(row: AdminArticleItem) {
  const reason = await promptReason(`违规下架：${row.title}`, '请输入下架原因（必填，1–500 字）')
  if (reason === null) return
  actingId.value = row.id
  try {
    await offShelfArticle(row.id, reason)
    ElMessage.success('已下架，前台立即不可见')
    await load()
  } catch (e) {
    showError(e)
    await load()
  } finally {
    actingId.value = null
  }
}

async function restore(row: AdminArticleItem) {
  try {
    await ElMessageBox.confirm(
      `确定恢复上架攻略《${row.title}》吗？恢复后前台立即可见，历史下架原因保留。`,
      '恢复上架',
      { type: 'info', confirmButtonText: '恢复上架', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await restoreArticle(row.id)
    ElMessage.success('已恢复上架')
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
        <el-select v-model="filters.status" clearable placeholder="全部状态" class="sel">
          <el-option v-for="opt in ARTICLE_STATUS_OPTIONS" :key="opt.value" :label="opt.label" :value="opt.value" />
        </el-select>
        <el-select v-model="filters.destinationId" clearable placeholder="全部目的地" class="sel">
          <el-option v-for="d in destinationOptions" :key="d.id" :label="d.name" :value="d.id" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          class="kw"
          clearable
          maxlength="50"
          placeholder="关键词（标题 / 正文纯文本）"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <span class="total">共 {{ total }} 篇</span>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column label="封面" width="90">
          <template #default="{ row }">
            <div class="cover" @click="openPreview(row)">
              <SafeImage :src="row.coverImg" :alt="row.title" />
            </div>
          </template>
        </el-table-column>
        <el-table-column label="标题" min-width="200">
          <template #default="{ row }">
            <span class="title" @click="openPreview(row)">{{ row.title }}</span>
            <div v-if="row.rejectReason" class="reason">理由：{{ row.rejectReason }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="authorNickname" label="作者" width="110" />
        <el-table-column label="目的地" width="110">
          <template #default="{ row }">{{ row.destinationName || '-' }}</template>
        </el-table-column>
        <el-table-column label="标签" min-width="150">
          <template #default="{ row }">
            <div class="tags">
              <el-tag v-for="tag in row.tags" :key="tag.id" size="small" type="info" effect="plain">
                {{ tag.name }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusMeta(row.status).type" size="small">{{ statusMeta(row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="浏览 / 赞 / 藏 / 评" width="150" align="center">
          <template #default="{ row }">
            {{ row.viewCount }} / {{ row.likeCount }} / {{ row.collectCount }} / {{ row.commentCount }}
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="160" />
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <div class="ops">
              <el-button link type="primary" size="small" @click="openPreview(row)">预览</el-button>
              <el-button
                v-if="row.status === 1"
                link
                type="success"
                size="small"
                :loading="actingId === row.id"
                @click="approve(row)"
              >
                通过
              </el-button>
              <el-button
                v-if="row.status === 1"
                link
                type="danger"
                size="small"
                :loading="actingId === row.id"
                @click="reject(row)"
              >
                驳回
              </el-button>
              <el-button
                v-if="row.status === 2"
                link
                type="warning"
                size="small"
                :loading="actingId === row.id"
                @click="offShelf(row)"
              >
                下架
              </el-button>
              <el-button
                v-if="row.status === 4"
                link
                type="success"
                size="small"
                :loading="actingId === row.id"
                @click="restore(row)"
              >
                恢复上架
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !records.length" description="没有符合条件的攻略" :image-size="70" />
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

    <el-dialog v-model="previewVisible" :title="`后台预览（不计浏览量）：${previewTitle}`" width="820px" top="6vh">
      <div v-loading="previewLoading" class="preview">
        <template v-if="previewDetail">
          <div class="preview-head">
            <el-tag :type="statusMeta(previewDetail.status).type">{{ statusMeta(previewDetail.status).label }}</el-tag>
            <span>作者：{{ previewDetail.authorNickname || '匿名' }}</span>
            <span>目的地：{{ previewDetail.destinationName || '-' }}</span>
            <span>标签：{{ previewDetail.tags.map((t) => t.name).join(' / ') || '-' }}</span>
            <span v-if="previewDetail.days !== null">{{ previewDetail.days }} 天</span>
            <span v-if="previewDetail.cost !== null">人均 ¥{{ previewDetail.cost }}</span>
          </div>
          <p v-if="previewDetail.rejectReason" class="preview-reason">
            理由留痕：{{ previewDetail.rejectReason }}
          </p>
          <p class="preview-meta">
            发布时间：{{ previewDetail.createTime }} · 最近更新：{{ previewDetail.updateTime }} · 浏览
            {{ previewDetail.viewCount }} · 点赞 {{ previewDetail.likeCount }} · 收藏 {{ previewDetail.collectCount }} ·
            评论 {{ previewDetail.commentCount }}
          </p>
          <div class="preview-cover">
            <SafeImage :src="previewDetail.coverImg" :alt="previewDetail.title" />
          </div>
          <h3 class="preview-title">{{ previewDetail.title }}</h3>
          <!-- 正文由后端 HtmlSanitizer 白名单过滤后落库 -->
          <div class="preview-content" v-html="previewDetail.content" />
        </template>
      </div>
    </el-dialog>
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
.sel {
  width: 150px;
}
.kw {
  width: 240px;
}
.total {
  margin-left: auto;
  font-size: 13px;
  color: #909399;
}
.cover {
  width: 64px;
  height: 42px;
  border-radius: 6px;
  overflow: hidden;
  cursor: pointer;
}
.title {
  cursor: pointer;
  color: #303133;
}
.title:hover {
  color: #409eff;
}
.reason {
  margin-top: 4px;
  font-size: 12px;
  color: #f56c6c;
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.ops {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
.preview {
  min-height: 240px;
}
.preview-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 13px;
  color: #606266;
}
.preview-reason {
  margin: 10px 0 0;
  padding: 8px 10px;
  background: #fef0f0;
  color: #f56c6c;
  border-radius: 6px;
  font-size: 13px;
}
.preview-meta {
  font-size: 12px;
  color: #909399;
}
.preview-cover {
  height: 240px;
  border-radius: 8px;
  overflow: hidden;
  margin-bottom: 14px;
}
.preview-title {
  margin: 0 0 10px;
  color: #303133;
}
.preview-content {
  line-height: 1.9;
  color: #303133;
  word-break: break-word;
}
.preview-content :deep(img) {
  max-width: 100%;
  display: block;
  margin: 8px 0;
}
</style>