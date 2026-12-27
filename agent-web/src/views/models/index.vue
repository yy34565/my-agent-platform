<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">模型配置</h2>
        <p class="page-desc">策略模式多模型工厂：按平台自动路由 ChatModel，支持在线增删改</p>
      </div>
      <div class="toolbar" style="margin: 0">
        <el-button @click="load">刷新</el-button>
        <el-button type="primary" @click="openEdit()">新增模型</el-button>
      </div>
    </div>
    <div class="card-box">
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="name" label="名称" min-width="140" />
        <el-table-column prop="model" label="模型标识" min-width="160" />
        <el-table-column prop="platform" label="平台" width="120" />
        <el-table-column prop="type" label="类型" width="100" />
        <el-table-column label="API Key" width="150">
          <template #default="{ row }">
            <span class="mono">{{ row.apikey ? row.apikey.slice(0, 8) + '****' : '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="temperature" label="温度" width="85" />
        <el-table-column prop="maxTokens" label="maxTokens" width="100" />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" :title="form.id ? '编辑模型' : '新增模型'" width="560px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="名称"><el-input v-model="form.name" placeholder="如 DeepSeek-V3" /></el-form-item>
        <el-form-item label="模型标识"><el-input v-model="form.model" placeholder="如 deepseek-chat" /></el-form-item>
        <el-form-item label="平台"><el-input v-model="form.platform" placeholder="如 deepseek / dashscope / ollama" /></el-form-item>
        <el-form-item label="类型"><el-input v-model="form.type" placeholder="如 chat" /></el-form-item>
        <el-form-item label="API Key"><el-input v-model="form.apikey" type="password" show-password placeholder="本地 Ollama 可留空" /></el-form-item>
        <el-form-item label="温度"><el-input-number v-model="form.temperature" :min="0" :max="2" :step="0.1" /></el-form-item>
        <el-form-item label="maxTokens"><el-input-number v-model="form.maxTokens" :min="64" :step="256" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sort" :min="0" /></el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const list = ref<any[]>([])
const loading = ref(false)
const dialog = ref(false)
const saving = ref(false)
const form = ref<any>({})

async function load() {
  loading.value = true
  try { list.value = (await request.get('/models')).data || [] } finally { loading.value = false }
}
function openEdit(row?: any) {
  form.value = row ? { ...row } : { name: '', model: '', platform: 'deepseek', type: 'chat', apikey: '', temperature: 0.7, maxTokens: 2048, sort: 0, status: 1 }
  dialog.value = true
}
async function save() {
  saving.value = true
  try {
    if (form.value.id) await request.put('/models/' + form.value.id, form.value)
    else await request.post('/models', form.value)
    ElMessage.success('保存成功')
    dialog.value = false
    load()
  } finally { saving.value = false }
}
async function remove(row: any) {
  await ElMessageBox.confirm('确定删除模型「' + row.name + '」？', '提示', { type: 'warning' })
  await request.delete('/models/' + row.id)
  ElMessage.success('已删除')
  load()
}
onMounted(load)
</script>
