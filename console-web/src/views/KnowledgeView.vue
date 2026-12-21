<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { knowledgeRebuild, knowledgeSearch, knowledgeSources } from '../api/client'

const sources = ref<string[]>([])
const query = ref('退款规则')
const chunks = ref<Array<{ source: string; title: string; text: string; score: number }>>([])
const ingestResult = ref('')
const loading = ref(false)

onMounted(refresh)

async function refresh() {
  const data = await knowledgeSources()
  sources.value = data.sources
}

async function doRebuild() {
  loading.value = true
  try {
    const result = await knowledgeRebuild()
    ingestResult.value = `已重建：${result.files} 个文件 / ${result.chunks} 个分块 / 失败 ${result.failures.length}`
    await refresh()
  } finally {
    loading.value = false
  }
}

async function doSearch() {
  if (!query.value.trim()) return
  loading.value = true
  try {
    const data = await knowledgeSearch(query.value, 5)
    chunks.value = data.chunks
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div>
    <div style="margin-bottom: 12px; display: flex; gap: 8px; align-items: center">
      <h3>知识库管理</h3>
      <el-button size="small" type="primary" :loading="loading" @click="doRebuild">重建索引</el-button>
      <span style="color: #67c23a; font-size: 12px">{{ ingestResult }}</span>
    </div>

    <el-card style="margin-bottom: 12px">
      <template #header>已索引文档（{{ sources.length }}）</template>
      <el-tag v-for="s in sources" :key="s" style="margin: 4px">{{ s }}</el-tag>
    </el-card>

    <el-card>
      <template #header>检索预览（向量 + 关键词混合 → RRF 融合 → 重排）</template>
      <div style="display: flex; gap: 8px; margin-bottom: 8px">
        <el-input v-model="query" style="width: 420px" @keyup.enter="doSearch" />
        <el-button :loading="loading" @click="doSearch">检索</el-button>
      </div>
      <el-table :data="chunks" size="small" border>
        <el-table-column prop="source" label="来源" width="180" />
        <el-table-column prop="title" label="标题" width="180" />
        <el-table-column prop="text" label="内容" show-overflow-tooltip />
        <el-table-column prop="score" label="分数" width="90" />
      </el-table>
    </el-card>
  </div>
</template>
