<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { adminMenuItems } from './menu'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const showMenu = computed(() => auth.role === 'ADMIN')

function logout() {
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <div class="shell">
    <header class="shell-header">
      <router-link to="/admin" class="brand">旅游攻略分享网站 · 后台</router-link>
      <nav class="nav">
        <router-link to="/">前台首页</router-link>
        <el-button link type="primary" @click="logout">退出登录</el-button>
      </nav>
    </header>

    <div class="shell-body">
      <aside class="shell-sidebar">
        <el-menu v-if="showMenu" router :default-active="route.path" class="menu">
          <el-menu-item v-for="item in adminMenuItems" :key="item.path" :index="item.path">
            {{ item.label }}
          </el-menu-item>
        </el-menu>
      </aside>

      <main class="shell-main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell {
  min-height: 100vh;
  background: #f5f7fa;
}
.shell-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 32px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}
.brand {
  font-weight: 700;
  font-size: 18px;
  color: #303133;
  text-decoration: none;
}
.nav {
  display: flex;
  align-items: center;
  gap: 16px;
  font-size: 14px;
}
.nav a {
  color: #409eff;
  text-decoration: none;
}
.shell-body {
  display: flex;
  align-items: stretch;
}
.shell-sidebar {
  flex: 0 0 200px;
  background: #fff;
  border-right: 1px solid #ebeef5;
  padding-top: 8px;
}
.menu {
  border-right: none;
}
.shell-main {
  flex: 1;
  min-width: 0;
}
</style>
