<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { login } from '../api/client'

const router = useRouter()
const username = ref('user1')
const password = ref('pass1')
const loading = ref(false)
const error = ref('')

async function submit() {
  loading.value = true
  error.value = ''
  try {
    const result = await login(username.value, password.value)
    localStorage.setItem('ag_token', result.token)
    localStorage.setItem('ag_user', result.displayName)
    router.push('/')
  } catch (e: any) {
    error.value = e?.response?.data?.message ?? '登录失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div style="display: flex; justify-content: center; align-items: center; height: 100vh; background: #f5f7fa">
    <el-card style="width: 380px">
      <template #header>AgentGuard 可治理智能体平台 · 登录</template>
      <el-form label-width="70px" @submit.prevent="submit">
        <el-form-item label="用户名">
          <el-input v-model="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="password" type="password" show-password />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="submit">登录</el-button>
          <span style="color: #f56c6c; margin-left: 12px; font-size: 12px">{{ error }}</span>
        </el-form-item>
      </el-form>
      <div style="color: #999; font-size: 12px">演示账号：user1/pass1、user2/pass2</div>
    </el-card>
  </div>
</template>
