<script setup lang="ts">
import { useRouter } from 'vue-router'
import { logout } from './api/client'

const router = useRouter()
const user = localStorage.getItem('ag_user') ?? ''

async function doLogout() {
  await logout()
  localStorage.removeItem('ag_token')
  localStorage.removeItem('ag_user')
  router.push('/login')
}
</script>

<template>
  <el-container style="height: 100vh">
    <el-aside width="200px" style="border-right: 1px solid #eee">
      <div style="padding: 16px; font-weight: 700">AgentGuard 控制台</div>
      <el-menu router default-active="/">
        <el-menu-item index="/">💬 对话</el-menu-item>
        <el-menu-item index="/audit">🧾 工具审计</el-menu-item>
        <el-menu-item index="/tools">🔌 工具目录</el-menu-item>
        <el-menu-item index="/knowledge">📚 知识库</el-menu-item>
        <el-menu-item index="/eval">🧪 安全评测</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header style="display: flex; justify-content: flex-end; align-items: center; border-bottom: 1px solid #eee">
        <span style="margin-right: 12px">{{ user }}</span>
        <el-button size="small" @click="doLogout">退出登录</el-button>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>
