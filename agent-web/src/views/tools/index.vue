<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">@Tool 工具清单</h2>
        <p class="page-desc">Spring AI MethodToolCallbackProvider 自动扫描 @Tool 方法，与 Markdown 技能、MCP 工具三轨合流注入模型</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>
    <div class="card-box">
      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column type="index" label="#" width="60" />
        <el-table-column prop="name" label="工具名称" min-width="220" />
        <el-table-column label="说明">
          <template #default="{ row }">
            <span class="muted">{{ desc(row.name) }}</span>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!rows.length && !loading" description="暂无 @Tool 工具" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import request from '@/utils/request'

const rows = ref<{ name: string }[]>([])
const loading = ref(false)

const DESCS: Record<string, string> = {
  weather_query: '按城市查询实时天气（演示工具）',
  simple_interest_calculator: '单利利息计算器（演示工具）'
}

function desc(name: string) {
  return DESCS[name] || '由 @Tool 注解自动注册的 Java 工具方法'
}

async function load() {
  loading.value = true
  try {
    const data = (await request.get('/tools')).data || []
    rows.value = data.map((name: string) => ({ name }))
  } finally { loading.value = false }
}
onMounted(load)
</script>
