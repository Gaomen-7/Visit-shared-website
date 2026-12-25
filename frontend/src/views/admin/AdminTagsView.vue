<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createTag, deleteTag, pageAdminTags, updateTag, type AdminTag } from '@/api/admin'
import { showError } from '@/api/http'

const keyword = ref('')
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AdminTag[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const form = reactive({ name: '' })
const formError = ref('')

onMounted(load)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminTags({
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
  formError.value = ''
  dialogVisible.value = true
}

function openEdit(row: AdminTag) {
  editingId.value = row.id
  form.name = row.name
  formError.value = ''
  dialogVisible.value = true
}

async function save() {
  const name = form.name.trim()
  if (!name) {
    formError.value = '标签名称不能为空'
    return
  }
  formError.value = ''
  saving.value = true
  try {
    if (editingId.value === null) {
      await createTag(name)
      ElMessage.success('标签已新增')
    } else {
      await updateTag(editingId.value, name)
      ElMessage.success('标签已更新')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    showError(e)
  } finally {
    saving.value = false
  }
}

async function remove(row: AdminTag) {
  try {
    await ElMessageBox.confirm(
      `确定删除标签「${row.name}」吗？删除后发布表单与攻略详情将不再展示该标签（历史关联留库不清理）。`,
      '删除标签',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteTag(row.id)
    ElMessage.success('标签已删除')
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
        <el-input
          v-model="keyword"
          class="kw"
          clearable
          maxlength="30"
          placeholder="按标签名称查询"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <span class="total">共 {{ total }} 个标签</span>
        <el-button type="success" class="add-btn" @click="openCreate">新增标签</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="name" label="名称" min-width="180" />
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column prop="updateTime" label="更新时间" width="170" />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !records.length" description="暂无标签" :image-size="70" />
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

    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增标签' : '编辑标签'" width="420px">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="标签名称" required>
          <el-input v-model="form.name" maxlength="30" show-word-limit placeholder="1–30 个字符，如：海岛" />
          <div v-if="formError" class="field-error">{{ formError }}</div>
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
.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
.field-error {
  margin-top: 4px;
  color: #f56c6c;
  font-size: 12px;
}
</style>