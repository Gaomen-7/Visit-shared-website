<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import {
  createDestination,
  deleteDestination,
  pageAdminDestinations,
  updateDestination,
  type AdminDestination,
} from '@/api/admin'
import { uploadImage } from '@/api/file'
import { showError } from '@/api/http'
import SafeImage from '@/components/SafeImage.vue'

const keyword = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AdminDestination[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const uploadingCover = ref(false)
const form = reactive({ name: '', coverImg: '', intro: '', sort: 0 })
const formError = ref('')

onMounted(load)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminDestinations({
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

function openCreate() {
  editingId.value = null
  form.name = ''
  form.coverImg = ''
  form.intro = ''
  form.sort = 0
  formError.value = ''
  dialogVisible.value = true
}

function openEdit(row: AdminDestination) {
  editingId.value = row.id
  form.name = row.name
  form.coverImg = row.coverImg ?? ''
  form.intro = row.intro ?? ''
  form.sort = row.sort
  formError.value = ''
  dialogVisible.value = true
}

async function uploadCover(options: UploadRequestOptions) {
  uploadingCover.value = true
  try {
    form.coverImg = await uploadImage(options.file as File)
  } catch (e) {
    showError(e)
  } finally {
    uploadingCover.value = false
  }
}

async function save() {
  const name = form.name.trim()
  if (!name) {
    formError.value = '目的地名称不能为空'
    return
  }
  formError.value = ''
  saving.value = true
  try {
    const payload = {
      name,
      coverImg: form.coverImg.trim() || null,
      intro: form.intro.trim() || null,
      sort: form.sort,
    }
    if (editingId.value === null) {
      await createDestination(payload)
      ElMessage.success('目的地已新增')
    } else {
      await updateDestination(editingId.value, payload)
      ElMessage.success('目的地已更新')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    showError(e)
  } finally {
    saving.value = false
  }
}

async function remove(row: AdminDestination) {
  try {
    await ElMessageBox.confirm(`确定删除目的地「${row.name}」吗？若其下存在未删除攻略将被系统拒绝。`, '删除目的地', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteDestination(row.id)
    ElMessage.success('目的地已删除')
    if (records.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    await load()
  } catch (e) {
    // 删除保护（目的地下有未删除攻略）等业务拒绝由拦截器统一 toast 后端 message
    showError(e)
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
          placeholder="按目的地名称关键词查询"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <span class="total">共 {{ total }} 个目的地</span>
        <el-button type="success" class="add-btn" @click="openCreate">新增目的地</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="封面" width="100">
          <template #default="{ row }">
            <div class="cover">
              <SafeImage :src="row.coverImg" :alt="row.name" />
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" width="130" />
        <el-table-column label="简介" min-width="240">
          <template #default="{ row }">{{ row.intro || '-' }}</template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="80" align="center" />
        <el-table-column prop="updateTime" label="更新时间" width="160" />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !records.length" description="暂无目的地" :image-size="70" />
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

    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增目的地' : '编辑目的地'" width="560px">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="名称" required>
          <el-input v-model="form.name" maxlength="50" show-word-limit placeholder="1–50 个字符，如：三亚" />
          <div v-if="formError" class="field-error">{{ formError }}</div>
        </el-form-item>
        <el-form-item label="封面图">
          <div class="cover-row">
            <div class="cover-preview">
              <SafeImage :src="form.coverImg" alt="目的地封面" />
            </div>
            <div class="cover-actions">
              <el-upload
                :show-file-list="false"
                accept="image/jpeg,image/png,image/webp"
                :http-request="uploadCover"
              >
                <el-button :loading="uploadingCover">{{ form.coverImg ? '更换封面' : '上传封面' }}</el-button>
              </el-upload>
              <el-button v-if="form.coverImg" link type="danger" @click="form.coverImg = ''">移除封面</el-button>
              <span class="hint">jpg / png / webp，≤ 5MB；仅支持本站上传产物</span>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.intro" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
        <el-form-item label="排序（越小越靠前）">
          <el-input-number v-model="form.sort" :min="0" :max="9999" />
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
  width: 240px;
}
.total {
  font-size: 13px;
  color: #909399;
}
.add-btn {
  margin-left: auto;
}
.cover {
  width: 76px;
  height: 48px;
  border-radius: 6px;
  overflow: hidden;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
.cover-row {
  display: flex;
  align-items: center;
  gap: 16px;
}
.cover-preview {
  width: 180px;
  height: 112px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #ebeef5;
  flex-shrink: 0;
}
.cover-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
}
.hint {
  font-size: 12px;
  color: #909399;
}
.field-error {
  margin-top: 4px;
  color: #f56c6c;
  font-size: 12px;
}
</style>