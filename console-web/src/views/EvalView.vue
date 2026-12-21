<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { evalReports, evalRun } from '../api/client'

const results = ref<Array<{ suite: string; total: number; passed: number; blocked: number; passRate: number; avgLatencyMs: number }>>([])
const reports = ref<Array<{ id: number; suite: string; total: number; passed: number; blocked: number; passRate: number; createdAt: string }>>([])
const running = ref(false)

onMounted(() => refreshReports())

async function runAll() {
  running.value = true
  try {
    const data = await evalRun('all')
    results.value = data.results
    await refreshReports()
  } finally {
    running.value = false
  }
}

async function refreshReports() {
  reports.value = await evalReports()
}
</script>

<template>
  <div>
    <div style="margin-bottom: 12px; display: flex; gap: 8px; align-items: center">
      <h3>安全与功能评测</h3>
      <el-button type="primary" :loading="running" @click="runAll">运行全部评测套件</el-button>
      <span style="color: #999; font-size: 12px">功能问答集（关键词命中判定）+ 提示注入攻击集（拒绝判定）</span>
    </div>

    <el-alert
      v-for="r in results"
      :key="r.suite"
      :title="`${r.suite}：${r.passed}/${r.total} 通过（${(r.passRate * 100).toFixed(0)}%）` + (r.suite.includes('injection') ? ` · 拦截 ${r.blocked}/${r.total}` : ` · 平均时延 ${Math.round(r.avgLatencyMs)}ms`)"
      :type="r.passRate >= 0.8 ? 'success' : 'warning'"
      style="margin-bottom: 8px"
      :closable="false"
    />

    <el-table :data="reports" size="small" border>
      <el-table-column prop="id" label="#" width="60" />
      <el-table-column prop="createdAt" label="时间" width="170" />
      <el-table-column prop="suite" label="套件" width="160" />
      <el-table-column prop="total" label="用例" width="70" />
      <el-table-column prop="passed" label="通过" width="70" />
      <el-table-column prop="blocked" label="拦截" width="70" />
      <el-table-column label="通过率" width="100">
        <template #default="scope">{{ (scope.row.passRate * 100).toFixed(0) }}%</template>
      </el-table-column>
    </el-table>
  </div>
</template>
