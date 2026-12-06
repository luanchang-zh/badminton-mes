import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ADMIN_ROLE, useUserStore } from '@/stores/user'
import { REPORT_VIEW_ROLES } from '@/constants/report'
import { flattenMenuRoutes, menuRoutes } from './routes'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'LoginView',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { title: '登录', hidden: true },
  },
  {
    path: '/screen',
    name: 'DashboardScreen',
    component: () => import('@/views/screen/DashboardScreenView.vue'),
    meta: { title: '实时数据大屏', hidden: true, roles: REPORT_VIEW_ROLES },
  },
  {
    path: '/',
    component: () => import('@/layouts/BasicLayout.vue'),
    redirect: '/dashboard',
    children: flattenMenuRoutes(menuRoutes),
  },
  {
    // 平板端独立分组：触摸优化布局
    path: '/tablet',
    component: () => import('@/layouts/TabletLayout.vue'),
    redirect: '/tablet/workbench',
    children: [
      {
        path: 'workbench',
        name: 'TabletDemo',
        component: () => import('@/views/tablet/TabletDemo.vue'),
        meta: { title: '平板工作台' },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  const userStore = useUserStore()
  // 登录页不需要会话；其余页面必须先完成登录，否则保存目标地址后跳转登录。
  if (to.path !== '/login' && !userStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && userStore.isLoggedIn) {
    return { path: '/' }
  }
  // meta.roles 页面级权限：与 usePermission 同口径（ADMIN 全通过，命中任一即可）
  const required = to.meta.roles
  if (required && required.length > 0) {
    const owned = userStore.roleCodes
    // 管理员拥有全量权限，普通用户只要命中页面声明的任一角色即可进入。
    const allowed = owned.includes(ADMIN_ROLE) || required.some((role) => owned.includes(role))
    if (!allowed) {
      ElMessage.warning('当前账号没有访问该页面的权限')
      return { path: '/dashboard' }
    }
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} - 羽毛球 MES` : '羽毛球 MES'
})

export default router
