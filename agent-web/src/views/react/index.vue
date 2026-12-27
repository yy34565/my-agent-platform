<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">ReAct 自主智能体</h2>
        <p class="page-desc">Planner → ReAct（Thought / Action / Observation 循环）→ Reflector → Summarizer，SSE 实时推送</p>
      </div>
    </div>
    <div class="card-box" style="margin-bottom: 14px">
      <el-form label-position="top">
        <el-form-item label="任务目标">
          <el-input v-model="task" type="textarea" :rows="3" placeholder="例如：查询北京天气，并按 10000 元、年利率 5%、3 年计算单利利息，最后给出一句风险结论" />
        </el-form-item>
        <div class="toolbar" style="margin: 0">
          <el-form-item label="模型" style="margin: 0">
            <el-select v-model="modelId" style="width: 200px">
              <el-option v-for="m in models" :key="m.id" :label="m.name + ' (' + m.model + ')'" :value="m.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="最大步数" style="margin: 0">
            <el-input-number v-model="maxSteps" :min="1" :max="20" />
          </el-form-item>
          <el-switch v-model="useTools" active-text="启用工具" />
          <el-button type="primary" :loading="running" @click="run">开始执行</el-button>
          <el-button v-if="running" type="danger" plain @click="stop">停止</el-button>
        </div>
      </el-form>
    </div>
    <div class="card-box">
      <div class="section-title">执行过程与报告</div>
      <div class="md-body" v-html="renderMd(output)"></div>
      <el-empty v-if="!output" description="输入任务并点击「开始执行」" :image-size="60" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { marked } from 'marked'
import request from '@/utils/request'
import { openSse, SseFrame } from '@/utils/sse'

const models = ref<any[]>([])
const modelId = ref(3)
const task = ref('')
const maxSteps = ref(8)
const useTools = ref(true)
const running = ref(false)
const output = ref('')
let es: EventSource | null = null

function renderMd(text: string) {
  return marked.parse(text || '', { async: false }) as string
}
function stop() {
  es?.close()
  es = null
  running.value = false
}
function run() {
  if (!task.value.trim()) return
  output.value = ''
  running.value = true
  const params = new URLSearchParams({
    task: task.value.trim(),
    modelId: String(modelId.value),
    maxSteps: String(maxSteps.value),
    useTools: String(useTools.value)
  })
  es = openSse('/api/react/stream?' + params.toString(), (frame: SseFrame, source: EventSource) => {
    if (frame.type === 'heartbeat') return
    if (frame.type === 'message') output.value += frame.content || ''
    else if (frame.type === 'error') { output.value += '\n\n[错误] ' + frame.content; running.value = false; source.close() }
    else if (frame.type === 'done') { running.value = false; source.close() }
  }, () => { running.value = false })
}
onMounted(async () => {
  try {
    const res = await request.get('/models')
    models.value = res.data || []
    if (models.value.some((m: any) => m.id === 3)) modelId.value = 3
    else if (models.value.length) modelId.value = models.value[0].id
  } catch { /* ignore */ }
})
</script>

<style scoped>
.section-title { font-weight: 600; margin-bottom: 12px; }
</style>
