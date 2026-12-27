<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">MCP 集成</h2>
        <p class="page-desc">支持 stdio / SSE / Streamable HTTP，连接后自动把 MCP 工具汇入模型工具集</p>
      </div>
      <div class="toolbar" style="margin: 0">
        <el-button :loading="busy" @click="seed">注册演示 Server</el-button>
        <el-button type="primary" @click="dialog = true">新增 Server</el-button>
        <el-button @click="loadTools">刷新工具清单</el-button>
      </div>
    </div>

    <div class="card-box" style="margin-bottom: 14px">
      <el-table :data="servers" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="name" label="服务名" min-width="160" />
        <el-table-column prop="description" label="描述" min-width="220" show-overflow-tooltip />
        <el-table-column label="传输方式" width="130">
          <template #default="{ row }">{{ transport(row.transportType) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'connected' ? 'success' : 'info'" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastConnectDt" label="最近连接" width="170" />
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="test(row)">测试连接</el-button>
            <el-button link type="primary" @click="openCall(row)">调用工具</el-button>
            <el-button v-if="row.status === 'connected'" link type="warning" @click="disconnect(row)">断开</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card-box">
      <div class="section-title">已连接 MCP Server 暴露的工具</div>
      <el-table :data="tools" size="small" stripe>
        <el-table-column prop="server" label="来源服务" width="170" />
        <el-table-column prop="name" label="工具名" width="180" />
        <el-table-column prop="description" label="描述" min-width="240" show-overflow-tooltip />
        <el-table-column label="输入 Schema">
          <template #default="{ row }"><span class="mono muted">{{ JSON.stringify(row.inputSchema || {}) }}</span></template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!tools.length" description="暂无已连接 MCP 工具，先点击「测试连接」" :image-size="50" />
    </div>

    <el-dialog v-model="dialog" title="注册 MCP Server" width="560px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="服务名"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" /></el-form-item>
        <el-form-item label="传输方式">
          <el-select v-model="form.transportType">
            <el-option :value="1" label="SSE" />
            <el-option :value="2" label="Streamable HTTP" />
            <el-option :value="3" label="Stdio 子进程" />
          </el-select>
        </el-form-item>
        <el-form-item label="Endpoint"><el-input v-model="form.endpoint" placeholder="SSE / HTTP 地址，stdio 可留空" /></el-form-item>
        <el-form-item label="启动命令"><el-input v-model="form.command" placeholder="stdio 命令，如 python" /></el-form-item>
        <el-form-item label="参数（逗号分隔）"><el-input v-model="argsText" placeholder="D:/my-agent/mcp-server/text_tools_mcp_server.py" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="addServer">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="callDialog" title="直接调用 MCP 工具" width="560px">
      <el-form :model="callForm" label-width="100px">
        <el-form-item label="目标服务"><el-input :model-value="callForm.serverName" disabled /></el-form-item>
        <el-form-item label="工具名"><el-input v-model="callForm.toolName" placeholder="如 word_count" /></el-form-item>
        <el-form-item label="参数 JSON">
          <el-input v-model="callForm.arguments" type="textarea" :rows="5" placeholder='{"text":"hello world"}' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="callDialog = false">关闭</el-button>
        <el-button type="primary" :loading="busy" @click="callTool">调用</el-button>
      </template>
      <div v-if="callResult" style="margin-top: 10px">
        <div class="section-title">返回结果</div>
        <pre class="json-view">{{ callResult }}</pre>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const servers = ref<any[]>([])
const tools = ref<any[]>([])
const loading = ref(false)
const busy = ref(false)
const dialog = ref(false)
const callDialog = ref(false)
const callResult = ref('')
const argsText = ref('')
const form = ref<any>({ name: '', description: '', transportType: 3, endpoint: '', command: '' })
const callForm = ref<any>({ serverId: null, serverName: '', toolName: '', arguments: '{}' })

function transport(t: number) {
  return ({ 1: 'SSE', 2: 'Streamable HTTP', 3: 'Stdio' } as any)[t] || ('type=' + t)
}
async function load() {
  loading.value = true
  try { servers.value = (await request.get('/mcp/servers')).data || [] } finally { loading.value = false }
}
async function loadTools() {
  try { tools.value = (await request.get('/mcp/tools')).data || [] } catch { tools.value = [] }
}
async function seed() {
  busy.value = true
  try {
    const res = await request.post('/mcp/seed')
    ElMessage.success(res.data?.created ? '演示 MCP Server 已注册' : '演示 Server 已存在')
    await load()
  } finally { busy.value = false }
}
async function addServer() {
  busy.value = true
  try {
    const payload = { ...form.value, args: argsText.value.split(',').map(s => s.trim()).filter(Boolean) }
    await request.post('/mcp/servers', payload)
    ElMessage.success('注册成功')
    dialog.value = false
    await load()
  } finally { busy.value = false }
}
async function test(row: any) {
  busy.value = true
  try {
    const res = await request.post(`/mcp/servers/${row.id}/test`)
    ElMessage.success('连接状态：' + res.data?.status)
    await load()
    await loadTools()
  } catch { /* message shown by interceptor */ } finally { busy.value = false }
}
async function disconnect(row: any) {
  await request.post(`/mcp/servers/${row.id}/disconnect`)
  ElMessage.success('已断开')
  await load()
  await loadTools()
}
function openCall(row: any) {
  callResult.value = ''
  callForm.value = { serverId: row.id, serverName: row.name, toolName: '', arguments: '{}' }
  callDialog.value = true
}
async function callTool() {
  busy.value = true
  try {
    let args = {}
    try { args = JSON.parse(callForm.value.arguments || '{}') } catch { ElMessage.error('参数不是合法 JSON'); return }
    const res = await request.post(`/mcp/servers/${callForm.value.serverId}/call`, {
      toolName: callForm.value.toolName, arguments: args
    })
    callResult.value = typeof res.data === 'string' ? res.data : JSON.stringify(res.data, null, 2)
  } finally { busy.value = false }
}
onMounted(() => { load(); loadTools() })
</script>

<style scoped>
.section-title { font-weight: 600; margin-bottom: 10px; }
</style>
