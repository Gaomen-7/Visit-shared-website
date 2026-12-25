<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageAdminUsers, updateUserStatus, type AdminUser } from '@/api/admin'
import { showError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import SafeImage from '@/components/SafeImage.vue'

const auth = useAuthStore()

const filters = reactive({ keyword: '', status: null as number | null })
const pageNum = ref(1)
const pageSize = ref(10)
const total = ref(0)
const records = ref<AdminUser[]>([])
const loading = ref(false)
const actingId = ref<number | null>(null)

const SELF_PROTECT_HINT = '不可对自身账号执行禁用/启用操作（系统自保护）'

onMounted(load)

async function load() {
  loading.value = true
  try {
    const data = await pageAdminUsers({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: filters.keyword.trim() || undefined,
      status: filters.status ?? undefined,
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
  filters.keyword = ''
  filters.status = null
  pageNum.value = 1
  void load()
}

function changePage(page: number) {
  pageNum.value = page
  void load()
}

function isSelf(row: AdminUser): boolean {
  return auth.user?.userId === row.id
}

async function toggleStatus(row: AdminUser) {
  const next = row.status === 1 ? 0 : 1
  const actionText = next === 0 ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(
      next === 0
        ? `确定禁用用户「${row.username}」吗？禁用后该账号将无法登录（历史数据保留）。`
        : `确定启用用户「${row.username}」吗？启用后该账号可正常登录。`,
      `${actionText}用户`,
      { type: 'warning', confirmButtonText: actionText, cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  actingId.value = row.id
  try {
    await updateUserStatus(row.id, next)
    ElMessage.success(`已${actionText}用户「${row.username}」`)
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
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          class="kw"
          clearable
          maxlength="50"
          placeholder="用户名 / 昵称关键词"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <span class="total">共 {{ total }} 个用户</span>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="records" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="头像" width="80">
          <template #default="{ row }">
            <div class="avatar">
              <SafeImage :src="row.avatar" :alt="row.nickname" :fallback="avatarPlaceholder" round />
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="用户名" width="130" />
        <el-table-column prop="nickname" label="昵称" width="130" />
        <el-table-column label="角色" width="95" align="center">
          <template #default="{ row }">
            <el-tag :type="row.role === 'ADMIN' ? 'danger' : 'info'" size="small">
              {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="简介" min-width="180">
          <template #default="{ row }">{{ row.intro || '-' }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="注册时间" width="160" />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-tag v-if="isSelf(row)" size="small" type="primary" effect="plain" class="self-tag">当前账号</el-tag>
            <el-tooltip v-if="isSelf(row)" :content="SELF_PROTECT_HINT" placement="top">
              <span>
                <el-button link size="small" disabled>{{ row.status === 1 ? '禁用' : '启用' }}</el-button>
              </span>
            </el-tooltip>
            <el-button
              v-else
              link
              :type="row.status === 1 ? 'danger' : 'success'"
              size="small"
              :loading="actingId === row.id"
              @click="toggleStatus(row)"
            >
              {{ row.status === 1 ? '禁用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !records.length" description="没有符合条件的用户" :image-size="70" />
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
.sel {
  width: 140px;
}
.kw {
  width: 230px;
}
.total {
  margin-left: auto;
  font-size: 13px;
  color: #909399;
}
.avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  overflow: hidden;
}
.self-tag {
  margin-right: 6px;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}
</style>