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
    // 目的地聚合页同样是公开页面。
    {
      path: '/destination/:id',
      name: 'destination',
      component: () => import('@/views/DestinationView.vue'),
    },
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
      component: () => import('@/views/admin/AdminLayout.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
      // 默认首屏为数据看板（spec 用户故事 2 的终态）。
      redirect: { name: 'admin-dashboard' },
      children: [
        {
          path: 'dashboard',
          name: 'admin-dashboard',
          component: () => import('@/views/admin/DashboardView.vue'),
        },
        {
          path: 'analysis',
          name: 'admin-analysis',
          component: () => import('@/views/admin/AnalysisView.vue'),
        },
        {
          path: 'audit',
          name: 'admin-article-audit',
          component: () => import('@/views/admin/ArticleAuditView.vue'),
        },
        {
          path: 'users',
          name: 'admin-users',
          component: () => import('@/views/admin/UserListView.vue'),
        },
        {
          path: 'comments',
          name: 'admin-comments',
          component: () => import('@/views/admin/CommentListView.vue'),
        },
        {
          path: 'tags',
          name: 'admin-tags',
          component: () => import('@/views/admin/TagListView.vue'),
        },
        {
          path: 'destinations',
          name: 'admin-destinations',
          component: () => import('@/views/admin/DestinationListView.vue'),
        },
        {
          path: 'carousels',
          name: 'admin-carousels',
          component: () => import('@/views/admin/CarouselListView.vue'),
        },
      ],
    },
    // 生产部署由 Nginx 把未命中的路径回落到 index.html，最终落到这里：站内 404 而不是 Nginx 默认错误页。
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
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
