<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createAdminTag,
  deleteAdminTag,
  listAdminTags,
  renameAdminTag,
  type AdminTag,
} from '@/api/adminTag'

const records = ref<AdminTag[]>([])
const loading = ref(false)
const creating = ref(false)
const newName = ref('')

onMounted(load)

async function load() {
  loading.value = true
  try {
    records.value = await listAdminTags()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function create() {
  const name = newName.value.trim()
  if (!name) {
    ElMessage.error('请输入标签名称')
    return
  }
  creating.value = true
  try {
    await createAdminTag(name)
    ElMessage.success(`已新增标签「${name}」，发布表单的标签选项即时可用`)
    newName.value = ''
    await load()
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    creating.value = false
  }
}

async function rename(row: AdminTag) {
  let input: string
  try {
    const result = await ElMessageBox.prompt('请输入新的标签名称（前台详情展示同步更新）', '改名', {
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      inputValue: row.name,
      inputValidator: (value: string) => (value.trim() ? true : '标签名称不能为空'),
    })
    input = result.value
  } catch {
    return
  }
  try {
    await renameAdminTag(row.id, input.trim())
    ElMessage.success(`已改名为「${input.trim()}」`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}

async function remove(row: AdminTag) {
  try {
    await ElMessageBox.confirm(
      `删除后标签「${row.name}」从前台发布选项与攻略详情展示中消失；历史攻略关联行留库不清理。确定删除吗？`,
      '删除标签',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteAdminTag(row.id)
    ElMessage.success('标签已删除')
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}
</script>

<template>
  <div class="content">
    <div class="toolbar">
      <h2 class="title">标签管理</h2>
      <p class="subtitle">
        维护标签体系：全量列表含已删标注（后台全集），新增后立即出现在发布表单的标签选项里，改名同步更新攻略详情展示；
        删除为逻辑删——历史关联行留库，名字可复用。
      </p>
    </div>

    <el-form class="create-bar" inline @submit.prevent>
      <el-form-item label="新增标签">
        <el-input
          v-model="newName"
          placeholder="输入标签名称（≤ 30 字）"
          maxlength="30"
          clearable
          class="name-input"
          @keyup.enter="create"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="creating" @click="create">新增</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="records" class="table" stripe>
      <el-table-column prop="id" label="ID" width="90" />
      <el-table-column prop="name" label="标签名称" min-width="220" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag v-if="row.deleted === 1" type="danger" size="small">已删</el-tag>
          <el-tag v-else type="success" size="small">正常</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :disabled="row.deleted === 1" @click="rename(row)">
            改名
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
.create-bar {
  margin-top: 16px;
  padding: 16px 16px 0;
  background: #fff;
  border-radius: 8px;
}
.name-input {
  width: 260px;
}
.table {
  margin-top: 16px;
  background: #fff;
  border-radius: 8px;
}
</style>
