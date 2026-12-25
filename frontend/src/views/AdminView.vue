<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const activeMenu = computed(() => route.path)
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '管理后台')
const displayName = computed(() => auth.user?.nickname ?? '管理员')

function logout() {
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <div class="admin-shell">
    <aside class="aside">
      <div class="brand">管理后台</div>
      <el-menu :default-active="activeMenu" router class="menu" background-color="#1f2d3d" text-color="#c0c4cc" active-text-color="#ffffff">
        <el-menu-item index="/admin">数据看板</el-menu-item>
        <el-menu-item index="/admin/articles">攻略审核</el-menu-item>
        <el-menu-item index="/admin/destinations">目的地管理</el-menu-item>
        <el-menu-item index="/admin/tags">标签管理</el-menu-item>
        <el-menu-item index="/admin/carousels">轮播图管理</el-menu-item>
        <el-menu-item index="/admin/users">用户管理</el-menu-item>
        <el-menu-item index="/admin/comments">评论治理</el-menu-item>
      </el-menu>
    </aside>

    <div class="main">
      <header class="topbar">
        <span class="crumb">{{ pageTitle }}</span>
        <div class="right">
          <span class="who">{{ displayName }}（管理员）</span>
          <el-button link type="primary" @click="router.push('/')">返回前台</el-button>
          <el-button link type="primary" @click="logout">退出登录</el-button>
        </div>
      </header>
      <div class="view">
        <router-view />
      </div>
    </div>
  </div>
</template>

<style scoped>
.admin-shell {
  display: flex;
  min-height: 100vh;
  background: #f0f2f5;
}
.aside {
  width: 210px;
  flex-shrink: 0;
  background: #1f2d3d;
  display: flex;
  flex-direction: column;
}
.brand {
  color: #fff;
  font-weight: 700;
  font-size: 17px;
  padding: 18px 20px 14px;
}
.menu {
  border-right: none;
  flex: 1;
}
.menu :deep(.el-menu-item.is-active) {
  background: #409eff;
}
.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.topbar {
  height: 56px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}
.crumb {
  font-weight: 600;
  color: #303133;
}
.right {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
}
.who {
  color: #909399;
}
.view {
  padding: 20px 24px 40px;
}
</style>