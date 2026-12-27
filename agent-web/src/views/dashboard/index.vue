<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">平台概览</h2>
        <p class="page-desc">Spring Boot WebFlux + Spring AI · 模型 / 工具 / 技能 / MCP / RAG 全链路状态</p>
      </div>
      <el-button :loading="loading" @click="loadAll">刷新数据</el-button>
    </div>

    <el-row :gutter="14">
      <el-col v-for="item in stats" :key="item.label" :xs="12" :sm="8" :md="4">
        <div class="card-box stat-card" @click="router.push(item.path)">
          <div class="stat-label">{{ item.label }}</div>
          <div class="stat-value">{{ item.value }}</div>
          <div class="stat-link">{{ item.desc }} →</div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="14" style="margin-top: 14px">
      <el-col :xs="24" :md="12">
        <div class="card-box">
          <div class="section-title">服务状态</div>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="应用健康">
              <span :class="health?.status === 'UP' ? 'tag-ok' : 'tag-off'">{{ health?.status || '未知' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="向量库">
              <span class="mono">{{ storage?.vectorStore || '-' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="对象存储 MinIO">
              <span :class="storage?.minioAvailable ? 'tag-ok' : 'tag-off'">
                {{ storage?.minioAvailable ? '在线' : '离线' }}
              </span>
              <span class="muted"> · {{ storage?.storage || '-' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="混合重排">
              <span class="mono">{{ storage?.reranker || '-' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="支持文档格式">
              <span class="muted">{{ formatExtensions(storage?.supportedExtensions) }}</span>
            </el-descriptions-item>
          </el-descriptions>
        </div>
      </el-col>
      <el-col :xs="24" :md="12">
        <div class="card-box">
          <div class="section-title">已注册 @Tool 工具</div>
          <div class="tool-tags">
            <el-tag v-for="t in tools" :key="t" type="primary" effect="plain">{{ t }}</el-tag>
            <el-empty v-if="!tools.length" description="暂无工具" :image-size="50" />
          </div>
          <div class="section-title" style="margin-top: 18px">快捷入口</div>
          <div class="quick-links">
            <el-button type="primary" plain @click="router.push('/chat')">开始 AI 对话</el-button>
            <el-button plain @click="router.push('/knowledge')">上传知识文档</el-button>
            <el-button plain @click="router.push('/graph')">运行工作流</el-button>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '@/utils/request'

const router = useRouter()
const loading = ref(false)
const health = ref<any>({})
const storage = ref<any>({})
const tools = ref<string[]>([])
const counts = ref({ models: 0, skills: 0, conversations: 0, knowledge: 0, documents: 0, mcp: 0, graph: 0 })
const stats = ref<any[]>([])

function formatExtensions(v: any) {
  if (Array.isArray(v)) return v.join(', ') || '-'
  return String(v || '-')
}

function renderStats() {
  const c = counts.value
  stats.value = [
    { label: 'AI 模型', value: c.models, desc: '模型配置', path: '/models' },
    { label: '@Tool 工具', value: tools.value.length, desc: '工具清单', path: '/tools' },
    { label: 'Markdown 技能', value: c.skills, desc: '热加载技能', path: '/skills' },
    { label: '对话会话', value: c.conversations, desc: '多轮记忆', path: '/chat' },
    { label: '知识文档', value: c.documents, desc: 'RAG 知识库', path: '/knowledge' },
    { label: 'MCP 服务', value: c.mcp, desc: '协议集成', path: '/mcp' }
  ]
}

async function loadAll() {
  loading.value = true
  try {
    const [h, st, tl, m, s, conv, k, d, mcp, g] = await Promise.allSettled([
      request.get('/health'),
      request.get('/rag/storage/status'),
      request.get('/tools'),
      request.get('/models'),
      request.get('/skills'),
      request.get('/conversations'),
      request.get('/rag/knowledge'),
      request.get('/rag/documents'),
      request.get('/mcp/servers'),
      request.get('/graph/templates')
    ])
    const val = (r: PromiseSettledResult<any>) => r.status === 'fulfilled' ? r.value?.data : null
    health.value = h.status === 'fulfilled' ? h.value : null
    storage.value = val(st) || {}
    tools.value = val(tl) || []
    counts.value = {
      models: (val(m) || []).length,
      skills: (val(s) || []).length,
      conversations: (val(conv) || []).length,
      knowledge: (val(k) || []).length,
      documents: (val(d) || []).length,
      mcp: (val(mcp) || []).length,
      graph: (val(g) || []).length
    }
    renderStats()
  } finally {
    loading.value = false
  }
}

onMounted(loadAll)
</script>

<style scoped>
.stat-card { cursor: pointer; transition: border-color .15s, transform .15s; }
.stat-card:hover { border-color: var(--ma-primary); transform: translateY(-2px); }
.stat-label { color: var(--ma-muted); font-size: 13px; }
.stat-value { font-size: 28px; font-weight: 700; margin: 6px 0; color: var(--ma-primary); }
.stat-link { font-size: 12px; color: var(--ma-muted); }
.section-title { font-weight: 600; margin-bottom: 12px; }
.tool-tags { display: flex; flex-wrap: wrap; gap: 8px; min-height: 30px; }
.quick-links { display: flex; flex-wrap: wrap; gap: 8px; }
</style>
