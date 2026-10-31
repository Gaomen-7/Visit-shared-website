<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import {
  createAdminDestination,
  deleteAdminDestination,
  listAdminDestinations,
  updateAdminDestination,
  type AdminDestination,
  type DestinationPayload,
} from '@/api/adminDestination'
import { uploadImage } from '@/api/file'
import coverPlaceholder from '@/assets/cover-placeholder.svg'

const records = ref<AdminDestination[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const uploading = ref(false)
const editingId = ref<number | null>(null)

const form = reactive({
  name: '',
  intro: '',
  sort: 0,
  coverImg: '',
})

const dialogTitle = computed(() => (editingId.value === null ? '新增目的地' : '编辑目的地'))

onMounted(load)

async function load() {
  loading.value = true
  try {
    records.value = await listAdminDestinations()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.name = ''
  form.intro = ''
  form.sort = nextSort()
  form.coverImg = ''
  dialogVisible.value = true
}

function openEdit(row: AdminDestination) {
  editingId.value = row.id
  form.name = row.name
  form.intro = row.intro ?? ''
  form.sort = row.sort
  form.coverImg = row.coverImg ?? ''
  dialogVisible.value = true
}

/** 新增时排序值默认排到末尾，管理员可再改。 */
function nextSort(): number {
  const active = records.value.filter((row) => row.deleted === 0)
  return active.length === 0 ? 0 : Math.max(...active.map((row) => row.sort)) + 1
}

function beforeCoverUpload(file: File): boolean {
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    ElMessage.error('封面只支持 jpg / png / webp')
    return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('封面大小不能超过 5MB')
    return false
  }
  return true
}

async function uploadCover(options: UploadRequestOptions) {
  uploading.value = true
  try {
    form.coverImg = await uploadImage(options.file as File)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    uploading.value = false
  }
}

async function save() {
  const name = form.name.trim()
  if (!name) {
    ElMessage.error('请输入目的地名称')
    return
  }
  const payload: DestinationPayload = {
    name,
    intro: form.intro.trim() || null,
    sort: form.sort,
    coverImg: form.coverImg || null,
  }

  saving.value = true
  try {
    if (editingId.value === null) {
      await createAdminDestination(payload)
      ElMessage.success(`已新增目的地「${name}」，前台入口与发布表单选项即时可用`)
    } else {
      await updateAdminDestination(editingId.value, payload)
      ElMessage.success(`已保存目的地「${name}」`)
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

async function remove(row: AdminDestination) {
  try {
    await ElMessageBox.confirm(
      `删除后目的地「${row.name}」从前台目的地入口与发布表单选项中消失；仍挂着未删除攻略时会被拒绝。确定删除吗？`,
      '删除目的地',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteAdminDestination(row.id)
    ElMessage.success('目的地已删除')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}
</script>

<template>
  <div class="content">
    <div class="toolbar">
      <div>
        <h2 class="title">目的地管理</h2>
        <p class="subtitle">
          维护目的地基础数据：全量列表含已删标注（后台全集），新增后前台目的地入口与发布表单选项同步出现；
          删除为逻辑删——仍挂着未删除攻略时会被拒绝，需先处理攻略。
        </p>
      </div>
      <el-button type="primary" @click="openCreate">新增目的地</el-button>
    </div>

    <el-table v-loading="loading" :data="records" class="table" stripe>
      <el-table-column prop="id" label="ID" width="90" />
      <el-table-column label="封面" width="96">
        <template #default="{ row }">
          <img class="cover-thumb" :src="row.coverImg || coverPlaceholder" alt="封面" />
        </template>
      </el-table-column>
      <el-table-column prop="name" label="目的地名称" min-width="140" />
      <el-table-column label="简介" min-width="240">
        <template #default="{ row }">
          <span class="intro-text">{{ row.intro || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag v-if="row.deleted === 1" type="danger" size="small">已删</el-tag>
          <el-tag v-else type="success" size="small">正常</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :disabled="row.deleted === 1" @click="openEdit(row)">
            编辑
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="520px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="目的地名称" required>
          <el-input v-model="form.name" placeholder="目的地名称（≤ 50 字）" maxlength="50" show-word-limit />
        </el-form-item>
        <el-form-item label="简介">
          <el-input
            v-model="form.intro"
            type="textarea"
            :rows="3"
            placeholder="目的地简介（≤ 500 字）"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="排序值">
          <el-input-number v-model="form.sort" :min="-99999" :max="99999" />
          <span class="hint">升序排列；并列时按 ID 升序。</span>
        </el-form-item>
        <el-form-item label="封面图">
          <div class="cover-area">
            <img class="cover-preview" :src="form.coverImg || coverPlaceholder" alt="封面预览" />
            <div class="cover-actions">
              <el-upload
                :show-file-list="false"
                accept="image/jpeg,image/png,image/webp"
                :before-upload="beforeCoverUpload"
                :http-request="uploadCover"
              >
                <el-button :loading="uploading">上传封面</el-button>
              </el-upload>
              <el-button v-if="form.coverImg" link type="danger" @click="form.coverImg = ''">
                移除封面
              </el-button>
              <span class="hint">jpg / png / webp，≤ 5MB</span>
            </div>
          </div>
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
.cover-thumb {
  width: 56px;
  height: 40px;
  object-fit: cover;
  border-radius: 4px;
}
.intro-text {
  color: #606266;
}
.cover-area {
  display: flex;
  align-items: center;
  gap: 16px;
}
.cover-preview {
  width: 120px;
  height: 84px;
  object-fit: cover;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #f5f7fa;
}
.cover-actions {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}
.hint {
  color: #909399;
  font-size: 12px;
}
</style>
