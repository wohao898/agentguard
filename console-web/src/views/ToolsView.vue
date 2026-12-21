<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { refreshCatalog, toolsCatalog } from '../api/client'

const snapshot = ref<{ version: number; entries: Array<{ service: string; url: string; tools: string[] }> } | null>(null)
const loading = ref(false)

onMounted(refresh)

async function refresh() {
  loading.value = true
  try {
    snapshot.value = await toolsCatalog()
  } finally {
    loading.value = false
  }
}

async function manualRefresh() {
  loading.value = true
  try {
    snapshot.value = (await refreshCatalog()) as any
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div>
    <div style="margin-bottom: 12px; display: flex; gap: 8px; align-items: center">
      <h3>MCP 工具目录（Nacos Registry）</h3>
      <el-tag>目录版本 v{{ snapshot?.version ?? '-' }}</el-tag>
      <el-button size="small" :loading="loading" @click="manualRefresh">立即刷新</el-button>
    </div>
    <el-empty v-if="!snapshot?.entries?.length" description="暂无已连接的 MCP 工具实例" />
    <el-card v-for="entry in snapshot?.entries ?? []" :key="entry.service + entry.url" style="margin-bottom: 12px">
      <template #header>
        <b>{{ entry.service }}</b>
        <span style="color: #999; margin-left: 8px; font-size: 12px">{{ entry.url }}</span>
      </template>
      <el-tag v-for="tool in entry.tools" :key="tool" style="margin: 4px">{{ tool }}</el-tag>
    </el-card>
    <p style="color: #999; font-size: 12px">
      工具服务上线/下线时目录自动刷新，运行时按版本重建编排图——Agent 不重启即可获得新工具。
    </p>
  </div>
</template>
