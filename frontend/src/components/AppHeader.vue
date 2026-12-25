<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import avatarPlaceholder from '@/assets/avatar-placeholder.svg'
import SafeImage from '@/components/SafeImage.vue'

const auth = useAuthStore()
const router = useRouter()
const displayName = computed(() => auth.user?.nickname ?? '游客')

function logout() {
  auth.clear()
  router.replace('/')
}
</script>

<template>
  <header class="app-header">
    <router-link to="/" class="brand">旅游攻略分享网站</router-link>
    <nav class="nav">
      <router-link to="/" exact-active-class="active">首页</router-link>
      <router-link to="/articles" active-class="active">攻略列表</router-link>
      <template v-if="auth.isLoggedIn">
        <router-link to="/article/new" active-class="active">写攻略</router-link>
        <router-link to="/user/profile" active-class="active">个人中心</router-link>
        <router-link v-if="auth.role === 'ADMIN'" to="/admin" active-class="active">管理后台</router-link>
        <span class="user">
          <span class="avatar">
            <SafeImage :src="auth.user?.avatar" :alt="displayName" :fallback="avatarPlaceholder" round />
          </span>
          <span class="hello">{{ displayName }}</span>
        </span>
        <el-button link type="primary" @click="logout">退出登录</el-button>
      </template>
      <template v-else>
        <router-link to="/login" active-class="active">登录</router-link>
        <router-link to="/register" active-class="active">注册</router-link>
      </template>
    </nav>
  </header>
</template>

<style scoped>
.app-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 32px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  position: sticky;
  top: 0;
  z-index: 10;
}
.brand {
  font-weight: 700;
  font-size: 18px;
  color: #303133;
  text-decoration: none;
  white-space: nowrap;
}
.nav {
  display: flex;
  align-items: center;
  gap: 18px;
  font-size: 14px;
}
.nav a {
  color: #409eff;
  text-decoration: none;
}
.nav a.active {
  color: #303133;
  font-weight: 600;
}
.user {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.avatar {
  width: 28px;
  height: 28px;
  overflow: hidden;
  border-radius: 50%;
  flex-shrink: 0;
}
.hello {
  color: #909399;
}
</style>