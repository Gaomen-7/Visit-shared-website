import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: () => import('@/views/HomeView.vue') },
    // 攻略列表与详情是公开页面，不经路由守卫。
    { path: '/articles', name: 'articles', component: () => import('@/views/ArticleListView.vue') },
    {
      path: '/article/new',
      name: 'article-new',
      component: () => import('@/views/ArticleEditView.vue'),
      meta: { requiresAuth: true },
    },
    { path: '/article/:id', name: 'article-detail', component: () => import('@/views/ArticleDetailView.vue') },
    {
      path: '/article/:id/edit',
      name: 'article-edit',
      component: () => import('@/views/ArticleEditView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/user/articles',
      name: 'my-articles',
      component: () => import('@/views/MyArticlesView.vue'),
      meta: { requiresAuth: true },
    },
    { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue') },
    { path: '/register', name: 'register', component: () => import('@/views/RegisterView.vue') },
    {
      path: '/user/profile',
      name: 'profile',
      component: () => import('@/views/ProfileView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/admin',
      name: 'admin',
      component: () => import('@/views/AdminView.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
    },
  ],
})

// 未登录访问受保护页 → 登录页并记住来源；非 ADMIN 打后台 → 回首页。
router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.requiresAuth && !auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && auth.role !== 'ADMIN') {
    return { path: '/' }
  }
  return true
})

export default router
