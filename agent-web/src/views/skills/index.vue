<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">动态技能（SKILL.md 热加载）</h2>
        <p class="page-desc">往 skills 目录放入 Markdown 文件即可热加载为 ToolCallback，无需重启服务</p>
      </div>
      <div class="toolbar" style="margin: 0">
        <el-button @click="load">刷新</el-button>
        <el-button type="primary" :loading="refreshing" @click="refresh">重新扫描目录</el-button>
      </div>
    </div>
    <div class="card-box">
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="name" label="技能标识" min-width="150" />
        <el-table-column prop="displayName" label="显示名" min-width="140" />
        <el-table-column prop="description" label="描述" min-width="260" show-overflow-tooltip />
        <el-table-column prop="scriptType" label="类型" width="110" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="输入参数 Schema" min-width="200">
          <template #default="{ row }">
            <span class="mono muted">{{ row.inputSchema || '-' }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const list = ref<any[]>([])
const loading = ref(false)
const refreshing = ref(false)

async function load() {
  loading.value = true
  try { list.value = (await request.get('/skills')).data || [] } finally { loading.value = false }
}
async function refresh() {
  refreshing.value = true
  try {
    const res = await request.post('/skills/refresh')
    ElMessage.success(res.data || '已重新扫描')
    load()
  } finally { refreshing.value = false }
}
onMounted(load)
</script>
