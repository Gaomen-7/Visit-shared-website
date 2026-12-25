import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', name: 'home', component: () => import('@/views/HomeView.vue') },
    { path: '/articles', name: 'articles', component: () => import('@/views/ArticleListView.vue') },
    { path: '/destination/:id(\\d+)', name: 'destination', component: () => import('@/views/DestinationView.vue') },
    {
      path: '/article/new',
      name: 'article-create',
      component: () => import('@/views/ArticleEditView.vue'),
      meta: { requiresAuth: true },
    },
    { path: '/article/:id(\\d+)', name: 'article-detail', component: () => import('@/views/ArticleDetailView.vue') },
    {
      path: '/article/:id(\\d+)/edit',
      name: 'article-edit',
      component: () => import('@/views/ArticleEditView.vue'),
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
      component: () => import('@/views/AdminView.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
      children: [
        {
          path: '',
          name: 'admin-dashboard',
          component: () => import('@/views/admin/AdminDashboardView.vue'),
          meta: { title: '数据看板' },
        },
        {
          path: 'articles',
          name: 'admin-articles',
          component: () => import('@/views/admin/AdminArticlesView.vue'),
          meta: { title: '攻略审核' },
        },
        {
          path: 'destinations',
          name: 'admin-destinations',
          component: () => import('@/views/admin/AdminDestinationsView.vue'),
          meta: { title: '目的地管理' },
        },
        {
          path: 'tags',
          name: 'admin-tags',
          component: () => import('@/views/admin/AdminTagsView.vue'),
          meta: { title: '标签管理' },
        },
        {
          path: 'carousels',
          name: 'admin-carousels',
          component: () => import('@/views/admin/AdminCarouselsView.vue'),
          meta: { title: '轮播图管理' },
        },
        {
          path: 'users',
          name: 'admin-users',
          component: () => import('@/views/admin/AdminUsersView.vue'),
          meta: { title: '用户管理' },
        },
        {
          path: 'comments',
          name: 'admin-comments',
          component: () => import('@/views/admin/AdminCommentsView.vue'),
          meta: { title: '评论治理' },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

// 未登录访问受保护页 → 登录页并记住来源；非 ADMIN 打后台 → 回首页（子路由 meta 合并自父级）。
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