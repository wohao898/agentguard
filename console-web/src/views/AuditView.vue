<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { auditList } from '../api/client'

const rows = ref<Array<Record<string, any>>>([])
const loading = ref(false)

onMounted(refresh)

async function refresh() {
  loading.value = true
  try {
    rows.value = await auditList(100)
  } finally {
    loading.value = false
  }
}

function format(row: Record<string, any>) {
  return new Date(row.occurredAt).toLocaleString()
}
</script>

<template>
  <div>
    <div style="margin-bottom: 12px; display: flex; gap: 8px">
      <h3>工具调用审计</h3>
      <el-button size="small" @click="refresh" :loading="loading">刷新</el-button>
    </div>
    <el-table :data="rows" size="small" border>
      <el-table-column label="时间" width="170">
        <template #default="scope">{{ format(scope.row) }}</template>
      </el-table-column>
      <el-table-column prop="userId" label="用户" width="80" />
      <el-table-column prop="toolName" label="工具" width="160" />
      <el-table-column prop="arguments" label="参数" show-overflow-tooltip />
      <el-table-column label="结果" width="90">
        <template #default="scope">
          <el-tag v-if="scope.row.denied" type="danger">策略拒绝</el-tag>
          <el-tag v-else-if="scope.row.success" type="success">成功</el-tag>
          <el-tag v-else type="warning">失败</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="durationMs" label="耗时(ms)" width="90" />
      <el-table-column prop="result" label="返回(节选)" show-overflow-tooltip />
    </el-table>
    <p style="color: #999; font-size: 12px">
      身份注入后的可信调用、策略拒绝、执行失败全部留痕；等待审批的调用不会出现在真实执行记录中。
    </p>
  </div>
</template>
