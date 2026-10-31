<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  changeUserRole,
  changeUserStatus,
  pageAdminUsers,
  resetUserPassword,
  type AdminUserCard,
  type UserRole,
} from '@/api/adminUser'

type RoleFilter = '' | UserRole
type StatusFilter = '' | 0 | 1

const filters = reactive<{ keyword: string; role: RoleFilter; status: StatusFilter }>({
  keyword: '',
  role: '',
  status: '',
})

const records = ref<AdminUserCard[]>([])
const total = ref(0)
const loading = ref(false)
const pageNum = ref(1)
const pageSize = ref(10)

onMounted(load)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminUsers({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: filters.keyword.trim() || undefined,
      role: filters.role || undefined,
      status: filters.status === '' ? undefined : filters.status,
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
  filters.role = ''
  filters.status = ''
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

async function toggleStatus(row: AdminUserCard) {
  const target: 0 | 1 = row.status === 1 ? 0 : 1
  const action = target === 1 ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      target === 0
        ? `禁用后 ${row.username} 将无法登录（已签发 token 至多 2 小时随过期失效）。确定禁用吗？`
        : `启用后 ${row.username} 可以重新登录。确定启用吗？`,
      `${action}账号`,
      { confirmButtonText: action, cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await changeUserStatus(row.id, target)
    ElMessage.success(`已${action}用户 ${row.username}`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}

async function resetPassword(row: AdminUserCard) {
  try {
    await ElMessageBox.confirm(
      `将把 ${row.username} 的密码重置为固定默认密码 123456（无邮件通道），确定重置吗？`,
      '重置密码',
      { confirmButtonText: '重置', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    const data = await resetUserPassword(row.id)
    ElMessage.success(`密码已重置为 ${data.password}，请告知用户`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
}

async function setRole(row: AdminUserCard, role: UserRole) {
  const action = role === 'ADMIN' ? '设为管理员' : '设为注册用户'
  try {
    await ElMessageBox.confirm(`确定把 ${row.username} ${action}吗？`, '角色分配', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await changeUserRole(row.id, role)
    ElMessage.success(`已把 ${row.username} ${action}`)
  } catch (e) {
    ElMessage.error((e as Error).message)
  }
  await load()
}
</script>

<template>
  <div class="content">
    <div class="toolbar">
      <h2 class="title">用户管理</h2>
      <p class="subtitle">账号治理：禁用 / 启用、重置密码、角色分配；禁用不影响其已通过攻略的前台可见性。</p>
    </div>

    <el-form class="filters" inline @submit.prevent>
      <el-form-item label="关键词">
        <el-input
          v-model="filters.keyword"
          placeholder="用户名 / 昵称"
          clearable
          class="keyword"
          @keyup.enter="search"
        />
      </el-form-item>
      <el-form-item label="角色">
        <el-select v-model="filters.role" class="select">
          <el-option label="全部" value="" />
          <el-option label="注册用户" value="USER" />
          <el-option label="管理员" value="ADMIN" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="filters.status" class="select">
          <el-option label="全部" value="" />
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="records" class="table" stripe>
      <el-table-column prop="username" label="用户名" min-width="160" />
      <el-table-column prop="nickname" label="昵称" min-width="130" />
      <el-table-column label="角色" width="110">
        <template #default="{ row }">
          <el-tag :type="row.role === 'ADMIN' ? 'warning' : 'info'" size="small">
            {{ row.role === 'ADMIN' ? '管理员' : '注册用户' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="注册时间" width="170" />
      <el-table-column label="操作" width="290" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="toggleStatus(row)">
            {{ row.status === 1 ? '禁用' : '启用' }}
          </el-button>
          <el-button size="small" @click="resetPassword(row)">重置密码</el-button>
          <el-button
            v-if="row.role === 'USER'"
            size="small"
            type="warning"
            plain
            @click="setRole(row, 'ADMIN')"
          >
            设为管理员
          </el-button>
          <el-button v-else size="small" plain @click="setRole(row, 'USER')">设为注册用户</el-button>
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
  width: 220px;
}
.select {
  width: 140px;
}
.table {
  margin-top: 16px;
  background: #fff;
  border-radius: 8px;
}
.pager {
  margin-top: 24px;
  justify-content: center;
}
</style>
