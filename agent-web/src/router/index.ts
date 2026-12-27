import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import Layout from '@/layout/index.vue'
import { getToken } from '@/utils/request'

export const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录', hidden: true }
  },
  {
    path: '/',
    component: Layout,
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('@/views/dashboard/index.vue'), meta: { title: '概览', icon: 'Odometer' } },
      { path: 'chat', name: 'Chat', component: () => import('@/views/chat/index.vue'), meta: { title: 'AI 对话', icon: 'ChatDotRound' } },
      { path: 'models', name: 'Models', component: () => import('@/views/models/index.vue'), meta: { title: '模型管理', icon: 'Cpu' } },
      { path: 'tools', name: 'Tools', component: () => import('@/views/tools/index.vue'), meta: { title: '工具清单', icon: 'Tools' } },
      { path: 'skills', name: 'Skills', component: () => import('@/views/skills/index.vue'), meta: { title: '动态技能', icon: 'MagicStick' } },
      { path: 'react', name: 'ReAct', component: () => import('@/views/react/index.vue'), meta: { title: 'ReAct 自主智能体', icon: 'Aim' } },
      { path: 'graph', name: 'Graph', component: () => import('@/views/graph/index.vue'), meta: { title: '工作流图引擎', icon: 'Share' } },
      { path: 'mcp', name: 'Mcp', component: () => import('@/views/mcp/index.vue'), meta: { title: 'MCP 集成', icon: 'Connection' } },
      { path: 'knowledge', name: 'Knowledge', component: () => import('@/views/knowledge/index.vue'), meta: { title: 'RAG 知识库', icon: 'Collection' } }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  if (to.path === '/login') {
    return getToken() ? '/dashboard' : true
  }
  if (!getToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router
