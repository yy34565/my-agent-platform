<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">工作流图引擎</h2>
        <p class="page-desc">DAG 状态机 + SpEL 条件分支 + 人工审批挂起 + 检查点时间旅行回溯</p>
      </div>
      <div class="toolbar" style="margin: 0">
        <el-button :loading="busy" @click="seed">初始化演示工作流</el-button>
        <el-button type="primary" :loading="busy" @click="createExec">创建执行实例</el-button>
      </div>
    </div>

    <el-row :gutter="14">
      <el-col :xs="24" :md="8">
        <div class="card-box">
          <div class="section-title">工作流模版</div>
          <el-select v-model="selectedTemplate" placeholder="选择模版" style="width: 100%" @change="loadTemplateDetail">
            <el-option v-for="t in templates" :key="t.id" :label="t.name + ' (#' + t.id + ')'" :value="t.id" />
          </el-select>
          <div v-if="templateDetail" style="margin-top: 14px">
            <div class="muted" style="font-size: 12px; margin-bottom: 8px">{{ templateDetail.template?.description }}</div>
            <el-tabs v-model="tab">
              <el-tab-pane label="节点" name="nodes">
                <div v-for="n in templateDetail.nodes" :key="n.nodeCode" class="mini-row">
                  <el-tag size="small" :type="n.type === 'TOOL' ? 'warning' : 'primary'">{{ n.type }}</el-tag>
                  <span>{{ n.name }}</span><span class="mono muted">{{ n.nodeCode }}</span>
                </div>
              </el-tab-pane>
              <el-tab-pane label="边" name="edges">
                <div v-for="(e, i) in templateDetail.edges" :key="i" class="mini-row mono">
                  {{ e.fromNodeCode }} → {{ e.toNodeCode }}
                  <span v-if="e.conditionExpression" class="muted">[{{ e.conditionExpression }}]</span>
                </div>
              </el-tab-pane>
            </el-tabs>
          </div>

          <div class="section-title" style="margin-top: 18px">最近执行实例</div>
          <div class="exec-list">
            <div v-for="e in executions" :key="e.id" class="exec-item" :class="{ active: e.id === selectedExec }" @click="selectExec(e.id)">
              <span>#{{ e.id }} · {{ statusText(e.status) }}</span>
              <span class="mono muted">{{ e.currentNodeCode || '-' }}</span>
            </div>
            <el-empty v-if="!executions.length" description="暂无执行实例" :image-size="40" />
          </div>
        </div>
      </el-col>

      <el-col :xs="24" :md="16">
        <div class="card-box">
          <div class="section-title" style="display: flex; justify-content: space-between; align-items: center">
            <span>执行详情</span>
            <div v-if="selectedExec" class="toolbar" style="margin: 0">
              <el-button size="small" plain @click="act('step')">单步推进</el-button>
              <el-button size="small" type="primary" @click="act('run')">自动运行</el-button>
              <el-button v-if="execStatus === 1" size="small" type="success" @click="act('resume')">人工审批通过并唤醒</el-button>
            </div>
          </div>
          <template v-if="detail">
            <el-descriptions :column="2" border size="small" style="margin-bottom: 14px">
              <el-descriptions-item label="实例 ID">#{{ detail.execution?.id }}</el-descriptions-item>
              <el-descriptions-item label="状态">{{ statusText(detail.execution?.status) }}</el-descriptions-item>
              <el-descriptions-item label="当前节点">{{ detail.execution?.currentNodeCode || '-' }}</el-descriptions-item>
              <el-descriptions-item label="检查点数量">{{ (detail.checkpoints || []).length }}</el-descriptions-item>
            </el-descriptions>
            <div class="section-title">共享工作区数据</div>
            <pre class="json-view">{{ pretty(detail.workspace) }}</pre>
            <div class="section-title" style="margin-top: 14px">检查点（时间旅行回溯）</div>
            <el-table :data="detail.checkpoints || []" size="small" stripe>
              <el-table-column prop="id" label="ID" width="70" />
              <el-table-column prop="nodeCode" label="节点" width="160" />
              <el-table-column prop="stepNo" label="步数" width="80" />
              <el-table-column label="操作" width="120">
                <template #default="{ row }">
                  <el-button link type="primary" size="small" @click="rewind(row.id)">回溯到此</el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
          <el-empty v-else description="选择或创建一个执行实例" :image-size="60" />
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const templates = ref<any[]>([])
const selectedTemplate = ref<number | null>(null)
const templateDetail = ref<any>(null)
const executions = ref<any[]>([])
const selectedExec = ref<number | null>(null)
const detail = ref<any>(null)
const execStatus = ref<number | null>(null)
const tab = ref('nodes')
const busy = ref(false)

function statusText(s: number | null) {
  return ({ 0: '初始化', 1: '等待人工审批', 2: '运行中', 3: '已完成', 4: '失败' } as any)[s as any] || ('status=' + s)
}
function pretty(v: any) {
  try { return JSON.stringify(v, null, 2) } catch { return String(v) }
}

async function load() {
  const [t, e] = await Promise.allSettled([request.get('/graph/templates'), request.get('/graph/executions')])
  templates.value = t.status === 'fulfilled' ? (t.value.data || []) : []
  executions.value = e.status === 'fulfilled' ? (e.value.data || []) : []
  if (!selectedTemplate.value && templates.value.length) {
    selectedTemplate.value = templates.value[0].id
    await loadTemplateDetail()
  }
}

async function seed() {
  busy.value = true
  try {
    const res = await request.post('/graph/seed')
    ElMessage.success(res.data?.created ? '演示工作流已初始化' : '演示工作流已存在')
    await load()
  } finally { busy.value = false }
}

async function loadTemplateDetail() {
  if (!selectedTemplate.value) return
  templateDetail.value = (await request.get('/graph/templates/' + selectedTemplate.value)).data
}

async function createExec() {
  busy.value = true
  try {
    const res = await request.post('/graph/executions', { graphId: selectedTemplate.value })
    ElMessage.success('已创建执行实例 #' + res.data.id)
    await load()
    await selectExec(res.data.id)
  } finally { busy.value = false }
}

async function selectExec(id: number) {
  selectedExec.value = id
  await refreshDetail()
}

async function refreshDetail() {
  if (!selectedExec.value) return
  const res = await request.get('/graph/executions/' + selectedExec.value)
  detail.value = res.data
  execStatus.value = res.data?.execution?.status
}

async function act(op: 'step' | 'run' | 'resume') {
  if (!selectedExec.value) return
  busy.value = true
  try {
    const res = await request.post(`/graph/executions/${selectedExec.value}/${op}`)
    detail.value = res.data
    execStatus.value = res.data?.execution?.status
    ElMessage.success(op === 'resume' ? '已审批唤醒' : op === 'run' ? '已运行至终态或挂起' : '已推进一步')
    await load()
  } finally { busy.value = false }
}

async function rewind(checkpointId: number) {
  if (!selectedExec.value) return
  const res = await request.post(`/graph/executions/${selectedExec.value}/rewind`, { checkpointId })
  detail.value = res.data
  execStatus.value = res.data?.execution?.status
  ElMessage.success('已回溯到检查点 #' + checkpointId)
}

onMounted(load)
</script>

<style scoped>
.section-title { font-weight: 600; margin-bottom: 10px; }
.mini-row { display: flex; align-items: center; gap: 8px; padding: 5px 0; font-size: 13px; flex-wrap: wrap; }
.exec-list { max-height: 240px; overflow: auto; }
.exec-item { display: flex; justify-content: space-between; padding: 8px 10px; border-radius: 6px; cursor: pointer; font-size: 13px; }
.exec-item:hover { background: #f3f6fc; }
.exec-item.active { background: #e8f0fe; color: var(--ma-primary); font-weight: 600; }
</style>
