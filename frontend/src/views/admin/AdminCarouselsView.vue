<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import {
  createCarousel,
  deleteCarousel,
  pageAdminArticles,
  pageAdminCarousels,
  updateCarousel,
  updateCarouselStatus,
  type AdminCarousel,
} from '@/api/admin'
import { listDestinationOptions, type DestinationOption } from '@/api/destination'
import { uploadImage } from '@/api/file'
import { showError } from '@/api/http'
import SafeImage from '@/components/SafeImage.vue'

const statusFilter = ref<number | null>(null)
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AdminCarousel[]>([])
const loading = ref(false)

const destinationOptions = ref<DestinationOption[]>([])
const articleOptions = ref<{ id: number; title: string }[]>([])

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const uploading = ref(false)
const formError = ref('')
const form = reactive({
  imgUrl: '',
  targetType: 'ARTICLE' as 'ARTICLE' | 'DESTINATION',
  targetId: null as number | null,
  sort: 0,
  status: 1,
})

const targetSelectOptions = computed(() => {
  const base =
    form.targetType === 'ARTICLE'
      ? articleOptions.value.map((a) => ({ id: a.id, label: `#${a.id} ${a.title}` }))
      : destinationOptions.value.map((d) => ({ id: d.id, label: `#${d.id} ${d.name}` }))
  if (form.targetId !== null && !base.some((o) => o.id === form.targetId)) {
    base.push({ id: form.targetId, label: `#${form.targetId}` })
  }
  return base
})

onMounted(async () => {
  await loadTargetOptions()
  await load()
})

async function loadTargetOptions() {
  try {
    const [destinations, articles] = await Promise.all([
      listDestinationOptions(),
      pageAdminArticles({ pageNum: 1, pageSize: 50 }),
    ])
    destinationOptions.value = destinations
    articleOptions.value = articles.records.map((a) => ({ id: a.id, title: a.title }))
  } catch (e) {
    showError(e)
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageAdminCarousels({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      status: statusFilter.value ?? undefined,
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

function targetLabel(row: AdminCarousel): string {
  if (row.targetType === 'ARTICLE') {
    const found = articleOptions.value.find((a) => a.id === row.targetId)
    return found ? `攻略 #${row.targetId} · ${found.title}` : `攻略 #${row.targetId}`
  }
  const found = destinationOptions.value.find((d) => d.id === row.targetId)
  return found ? `目的地 #${row.targetId} · ${found.name}` : `目的地 #${row.targetId}`
}

function openCreate() {
  editingId.value = null
  form.imgUrl = ''
  form.targetType = 'ARTICLE'
  form.targetId = null
  form.sort = records.value.length ? Math.max(...records.value.map((r) => r.sort)) + 1 : 1
  form.status = 1
  formError.value = ''
  dialogVisible.value = true
}

function openEdit(row: AdminCarousel) {
  editingId.value = row.id
  form.imgUrl = row.imgUrl
  form.targetType = row.targetType
  form.targetId = row.targetId
  form.sort = row.sort
  form.status = row.status
  formError.value = ''
  dialogVisible.value = true
}

function onTargetTypeChange() {
  form.targetId = null
}

async function uploadImg(options: UploadRequestOptions) {
  uploading.value = true
  try {
    form.imgUrl = await uploadImage(options.file as File)
  } catch (e) {
    showError(e)
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (!form.imgUrl.trim()) {
    formError.value = '请先上传轮播图片'
    return
  }
  if (form.targetId === null) {
    formError.value = '请选择跳转目标'
    return
  }
  formError.value = ''
  saving.value = true
  try {
    const payload = {
      imgUrl: form.imgUrl.trim(),
      targetType: form.targetType,
      targetId: form.targetId,
      sort: form.sort,
      status: form.status,
    }
    if (editingId.value === null) {
      await createCarousel(payload)
      ElMessage.success('轮播项已新增')
    } else {
      await updateCarousel(editingId.value, payload)
      ElMessage.success('轮播项已更新')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    showError(e)
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: AdminCarousel, value: string | number | boolean) {
  const next = Number(value)
  try {
    await updateCarouselStatus(row.id, next)
    ElMessage.success(next === 1 ? '已启用，首页轮播同步生效' : '已停用，首页轮播同步下线')
  } catch (e) {
    showError(e)
  } finally {
    await load()
  }
}

async function remove(row: AdminCarousel) {
  try {
    await ElMessageBox.confirm('确定删除该轮播项吗？删除后首页轮播同步生效。', '删除轮播项', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteCarousel(row.id)
    ElMessage.success('轮播项已删除')
    if (records.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    await load()
  } catch (e) {
    showError(e)
  }
}
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="filter-card">
      <div class="filter-row">
        <el-select v-model="statusFilter" clearable placeholder="全部状态" class="sel" @change="search">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <span class="total">共 {{ total }} 条轮播</span>
        <el-button type="success" class="add-btn" @click="openCreate">新增轮播</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="图片" width="150">
          <template #default="{ row }">
            <div class="img-thumb">
              <SafeImage :src="row.imgUrl" :alt="`轮播 ${row.id}`" />
            </div>
          </template>
        </el-table-column>
        <el-table-column label="跳转目标（类型选择器）" min-width="260">
          <template #default="{ row }">{{ targetLabel(row) }}</template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="80" align="center" />
        <el-table-column label="启用状态" width="110" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status"
              :active-value="1"
              :inactive-value="0"
              active-text="启用"
              inactive-text="停用"
              inline-prompt
              @change="(value: string | number | boolean) => toggleStatus(row, value)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="160" />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !records.length" description="暂无轮播项" :image-size="70" />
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

    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增轮播' : '编辑轮播'" width="560px">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="轮播图片" required>
          <div class="upload-row">
            <div class="img-preview">
              <SafeImage :src="form.imgUrl" alt="轮播图片" />
            </div>
            <div class="upload-actions">
              <el-upload :show-file-list="false" accept="image/jpeg,image/png,image/webp" :http-request="uploadImg">
                <el-button :loading="uploading">{{ form.imgUrl ? '更换图片' : '上传图片' }}</el-button>
              </el-upload>
              <span class="hint">jpg / png / webp，≤ 5MB；必须为本站上传的相对路径</span>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="跳转目标类型" required>
          <el-radio-group v-model="form.targetType" @change="onTargetTypeChange">
            <el-radio-button value="ARTICLE">攻略</el-radio-button>
            <el-radio-button value="DESTINATION">目的地</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="跳转目标对象" required>
          <el-select v-model="form.targetId" filterable placeholder="请选择要跳转的攻略 / 目的地" class="full">
            <el-option v-for="opt in targetSelectOptions" :key="opt.id" :label="opt.label" :value="opt.id" />
          </el-select>
          <div class="hint">仅使用类型 + 对象选择器，不支持自由文本外链（GDD FR-ADMIN-CAR-01）</div>
        </el-form-item>
        <el-form-item label="排序（越小越靠前）">
          <el-input-number v-model="form.sort" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="启用状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="停用" />
        </el-form-item>
        <div v-if="formError" class="field-error">{{ formError }}</div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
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
.total {
  font-size: 13px;
  color: #909399;
}
.add-btn {
  margin-left: auto;
}
.img-thumb {
  width: 128px;
  height: 60px;
  border-radius: 6px;
  overflow: hidden;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
.upload-row {
  display: flex;
  align-items: center;
  gap: 16px;
}
.img-preview {
  width: 200px;
  height: 96px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #ebeef5;
  flex-shrink: 0;
}
.upload-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
}
.full {
  width: 100%;
}
.hint {
  font-size: 12px;
  color: #909399;
}
.field-error {
  color: #f56c6c;
  font-size: 12px;
}
</style>