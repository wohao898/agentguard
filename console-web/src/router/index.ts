import { createRouter, createWebHistory } from 'vue-router'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('../views/LoginView.vue') },
    { path: '/', component: () => import('../views/ChatView.vue') },
    { path: '/audit', component: () => import('../views/AuditView.vue') },
    { path: '/tools', component: () => import('../views/ToolsView.vue') },
    { path: '/knowledge', component: () => import('../views/KnowledgeView.vue') },
    { path: '/eval', component: () => import('../views/EvalView.vue') }
  ]
})

router.beforeEach((to) => {
  if (to.path !== '/login' && !localStorage.getItem('ag_token')) {
    return '/login'
  }
})
