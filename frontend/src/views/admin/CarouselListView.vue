<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import {
  createAdminCarousel,
  deleteAdminCarousel,
  listAdminCarousels,
  updateAdminCarousel,
  type AdminCarousel,
  type CarouselPayload,
  type CarouselTargetType,
} from '@/api/adminCarousel'
import { listDestinations } from '@/api/destination'
import { pageArticles } from '@/api/article'
import { uploadImage } from '@/api/file'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

interface TargetOption {
  value: number
  label: string
}

const records = ref<AdminCarousel[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const uploading = ref(false)
const editingId = ref<number | null>(null)

const articleOptions = ref<TargetOption[]>([])
const destinationOptions = ref<TargetOption[]>([])
const targetLoading = ref(false)

const form = reactive({
  imgUrl: '',
  targetType: 'ARTICLE' as CarouselTargetType,
  targetId: null as number | null,
  sort: 0,
  status: 1,
})

const dialogTitle = computed(() => (editingId.value === null ? '新增轮播' : '编辑轮播'))
const currentOptions = computed(() =>
  form.targetType === 'ARTICLE' ? articleOptions.value : destinationOptions.value,
)

onMounted(load)

async function load() {
  loading.value = true
  try {
    records.value = await listAdminCarousels()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.imgUrl = ''
  form.targetType = 'ARTICLE'
  form.targetId = null
  form.sort = nextSort()
  form.status = 1
  dialogVisible.value = true
  void ensureOptions('ARTICLE')
}

async function openEdit(row: AdminCarousel) {
  editingId.value = row.id
  form.imgUrl = row.imgUrl ?? ''
  form.targetType = row.targetType
  form.targetId = row.targetId
  form.sort = row.sort
  form.status = row.status
  dialogVisible.value = true
  await ensureOptions(row.targetType, row)
}

/** 新增时排序值默认排到末尾，管理员可再改。 */
function nextSort(): number {
  const active = records.value.filter((row) => row.deleted === 0)
  return active.length === 0 ? 0 : Math.max(...active.map((row) => row.sort)) + 1
}

/** 选择器候选只来自前台有效数据：未删除目的地与前台可见攻略。 */
async function ensureOptions(type: CarouselTargetType, row?: AdminCarousel) {
  if (type === 'ARTICLE') {
    if (articleOptions.value.length === 0) {
      await searchArticles('')
    }
  } else if (destinationOptions.value.length === 0) {
    await loadDestinations()
  }
  if (row && !optionExists(type, row.targetId)) {
    const fallback: TargetOption = {
      value: row.targetId,
      label: row.targetName ?? `#${row.targetId}`,
    }
    if (type === 'ARTICLE') {
      articleOptions.value = [fallback, ...articleOptions.value]
    } else {
      destinationOptions.value = [fallback, ...destinationOptions.value]
    }
  }
}

function optionExists(type: CarouselTargetType, value: number): boolean {
  const options = type === 'ARTICLE' ? articleOptions.value : destinationOptions.value
  return options.some((option) => option.value === value)
}

async function loadDestinations() {
  try {
    destinationOptions.value = (await listDestinations()).map((item) => ({
      value: item.id,
      label: item.name,
    }))
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function searchArticles(keyword: string) {
  targetLoading.value = true
  try {
    const data = await pageArticles({
      pageNum: 1,
      pageSize: 50,
      keyword: keyword.trim() || undefined,
    })
    articleOptions.value = data.records.map((item) => ({ value: item.id, label: item.title }))
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    targetLoading.value = false
  }
}

function onTargetTypeChange(value: string | number | boolean) {
  const type = value as CarouselTargetType
  form.targetId = null
  void ensureOptions(type)
}

function beforeImageUpload(file: File): boolean {
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    ElMessage.error('轮播图只支持 jpg / png / webp')
    return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('轮播图大小不能超过 5MB')
    return false
  }
  return true
}

async function uploadCarouselImage(options: UploadRequestOptions) {
  uploading.value = true
  try {
    form.imgUrl = await uploadImage(options.file as File)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (form.targetId === null) {
    ElMessage.error('请选择跳转目标')
    return
  }
  const payload: CarouselPayload = {
    imgUrl: form.imgUrl || null,
    targetType: form.targetType,
    targetId: form.targetId,
    sort: form.sort,
    status: form.status,
  }

  saving.value = true
  try {
    if (editingId.value === null) {
      await createAdminCarousel(payload)
      ElMessage.success('已新增轮播项')
    } else {
      await updateAdminCarousel(editingId.value, payload)
      ElMessage.success('已保存轮播项')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: AdminCarousel) {
  const target: 0 | 1 = row.status === 1 ? 0 : 1
  const action = target === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(
      target === 0
        ? '停用后该轮播项立即从首页消失。确定停用吗？'
        : '启用后该轮播项将按排序值出现在首页。确定启用吗？',
      `${action}轮播`,
      { type: 'warning', confirmButtonText: action, cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await updateAdminCarousel(row.id, {
      imgUrl: row.imgUrl,
      targetType: row.targetType,
      targetId: row.targetId,
      sort: row.sort,
      status: target,
    })
    ElMessage.success(`已${action}轮播项`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}

async function remove(row: AdminCarousel) {
  try {
    await ElMessageBox.confirm(
      '删除后该轮播项从首页永久下线（逻辑删，后台列表保留记录）。确定删除吗？',
      '删除轮播',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteAdminCarousel(row.id)
    ElMessage.success('轮播项已删除')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}

function targetTypeLabel(type: CarouselTargetType): string {
  return type === 'ARTICLE' ? '攻略' : '目的地'
}
</script>

<template>
  <div class="content">
    <div class="toolbar">
      <div>
        <h2 class="title">轮播管理</h2>
        <p class="subtitle">
          维护首页轮播：跳转目标用「类型（攻略 / 目的地）+ 对象」选择器指定，只列出前台可见攻略与未删除目的地；
          全量列表含停用与已删标注，排序值升序决定首页展示顺序。
        </p>
      </div>
      <el-button type="primary" @click="openCreate">新增轮播</el-button>
    </div>

    <el-table v-loading="loading" :data="records" class="table" stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column label="轮播图" width="110">
        <template #default="{ row }">
          <img class="carousel-thumb" :src="row.imgUrl || coverPlaceholder" alt="轮播图" />
        </template>
      </el-table-column>
      <el-table-column label="跳转目标" min-width="240">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ targetTypeLabel(row.targetType) }}</el-tag>
          <span class="target-name">{{ row.targetName || `#${row.targetId}` }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag v-if="row.deleted === 1" type="danger" size="small">已删</el-tag>
          <el-tag v-else-if="row.status === 1" type="success" size="small">启用</el-tag>
          <el-tag v-else type="info" size="small">停用</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :disabled="row.deleted === 1" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" :disabled="row.deleted === 1" @click="toggleStatus(row)">
            {{ row.status === 1 ? '停用' : '启用' }}
          </el-button>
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="轮播图">
          <div class="image-area">
            <img class="image-preview" :src="form.imgUrl || coverPlaceholder" alt="轮播图预览" />
            <div class="image-actions">
              <el-upload
                :show-file-list="false"
                accept="image/jpeg,image/png,image/webp"
                :before-upload="beforeImageUpload"
                :http-request="uploadCarouselImage"
              >
                <el-button :loading="uploading">上传图片</el-button>
              </el-upload>
              <el-button v-if="form.imgUrl" link type="danger" @click="form.imgUrl = ''">
                移除图片
              </el-button>
              <span class="hint">可留空（首页走占位图）；jpg / png / webp，≤ 5MB</span>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="跳转目标类型" required>
          <el-radio-group v-model="form.targetType" @change="onTargetTypeChange">
            <el-radio-button value="ARTICLE">攻略</el-radio-button>
            <el-radio-button value="DESTINATION">目的地</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="跳转目标" required>
          <el-select
            v-model="form.targetId"
            filterable
            :remote="form.targetType === 'ARTICLE'"
            :remote-method="searchArticles"
            :loading="targetLoading"
            placeholder="选择前台可见攻略或未删除目的地"
            class="target-select"
          >
            <el-option
              v-for="option in currentOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <span class="hint">候选只包含前台可见攻略与未删除目的地，保存时后端再次校验目标有效性。</span>
        </el-form-item>
        <el-form-item label="排序值">
          <el-input-number v-model="form.sort" :min="-99999" :max="99999" />
          <span class="hint">升序排列；并列时按 ID 升序。</span>
        </el-form-item>
        <el-form-item label="启用状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
          <span class="hint">停用项不出现在首页，但仍保留在后台列表。</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.content {
  max-width: 1180px;
  margin: 28px auto 48px;
  padding: 0 24px;
}
.toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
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
.table {
  margin-top: 16px;
  background: #fff;
  border-radius: 8px;
}
.carousel-thumb {
  width: 96px;
  height: 48px;
  object-fit: cover;
  border-radius: 4px;
  background: #f5f7fa;
}
.target-name {
  margin-left: 8px;
  color: #606266;
}
.image-area {
  display: flex;
  align-items: center;
  gap: 16px;
}
.image-preview {
  width: 160px;
  height: 90px;
  object-fit: cover;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #f5f7fa;
}
.image-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}
.target-select {
  width: 100%;
}
.hint {
  margin-left: 8px;
  color: #909399;
  font-size: 12px;
}
</style>
