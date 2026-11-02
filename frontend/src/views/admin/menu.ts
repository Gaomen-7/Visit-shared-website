/**
 * 后台侧边菜单的唯一配置源：后续每张功能票把自己的菜单项追加到这一份清单里。
 * path 与 router/index.ts 中 /admin 的子路由一一对应，顺序即菜单顺序。
 */
export interface AdminMenuItem {
  path: string
  label: string
}

export const adminMenuItems: AdminMenuItem[] = [
  { path: '/admin/dashboard', label: '数据看板' },
  { path: '/admin/analysis', label: '数据分析' },
  { path: '/admin/audit', label: '攻略审核' },
  { path: '/admin/users', label: '用户管理' },
  { path: '/admin/comments', label: '评论管理' },
  { path: '/admin/tags', label: '标签管理' },
  { path: '/admin/destinations', label: '目的地管理' },
  { path: '/admin/carousels', label: '轮播管理' },
]
