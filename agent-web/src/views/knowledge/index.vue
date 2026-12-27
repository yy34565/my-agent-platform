<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2 class="page-title">RAG 知识库</h2>
        <p class="page-desc">原件存 MinIO → Tika 解析 → 切片 → Ollama bge-m3 向量化 → Qdrant 检索 → 混合重排</p>
      </div>
      <div class="toolbar" style="margin: 0">
        <el-button :loading="busy" @click="loadAll">刷新</el-button>
        <el-button type="primary" @click="addKnowledgeDialog = true">新建知识库</el-button>
      </div>
    </div>

    <div class="card-box status-bar" style="margin-bottom: 14px">
      <el-tag :type="storage.minioAvailable ? 'success' : 'danger'" size="small">
        MinIO {{ storage.minioAvailable ? '在线' : '离线' }}
      </el-tag>
      <span class="muted">向量库：<b class="mono">{{ storage.vectorStore || '-' }}</b></span>
      <span class="muted">存储：<b class="mono">{{ storage.storage || '-' }}</b></span>
      <span class="muted">重排：<b class="mono">{{ storage.reranker || '-' }}</b></span>
      <span class="muted">支持格式：{{ formatExtensions(storage.supportedExtensions) }}</span>
    </div>

    <el-row :gutter="14">
      <el-col :xs="24" :md="5">
        <div class="card-box">
          <div class="section-title">知识库列表</div>
          <div class="kb-item" :class="{ active: !knowledgeId }" @click="selectKnowledge(null)">
            <span>全部知识库</span><el-tag size="small" type="info">{{ allDocCount }}</el-tag>
          </div>
          <div v-for="k in knowledgeList" :key="k.id" class="kb-item" :class="{ active: k.id === knowledgeId }" @click="selectKnowledge(k.id)">
            <span>{{ k.name }}</span>
            <el-tag size="small" effect="plain">#{{ k.id }}</el-tag>
          </div>
          <el-empty v-if="!knowledgeList.length" description="暂无知识库" :image-size="45" />
        </div>
      </el-col>

      <el-col :xs="24" :md="19">
        <div class="card-box">
          <el-tabs v-model="tab">
            <el-tab-pane label="文档管理" name="docs">
              <div class="toolbar">
                <el-button type="primary" :loading="busy" @click="uploadDialog = true">上传文件（PDF/DOCX/TXT）</el-button>
                <el-button plain @click="textDialog = true">粘贴文本入库</el-button>
                <el-button plain @click="loadDocuments">刷新列表</el-button>
                <span class="muted" style="font-size: 12px">原件可从 MinIO 下载，删除同步清理 Qdrant 向量</span>
              </div>
              <el-table :data="documents" v-loading="loading" stripe size="small">
                <el-table-column prop="id" label="ID" width="65" />
                <el-table-column label="知识库" width="110">
                  <template #default="{ row }">{{ kbName(row.knowledgeId) }}</template>
                </el-table-column>
                <el-table-column prop="name" label="文档名" min-width="180" show-overflow-tooltip />
                <el-table-column prop="contentLength" label="字数" width="85" />
                <el-table-column prop="tokens" label="Tokens" width="85" />
                <el-table-column prop="segmentMaxTokens" label="切片大小" width="90" />
                <el-table-column label="操作" width="220" fixed="right">
                  <template #default="{ row }">
                    <el-button link type="primary" size="small" @click="showSegments(row)">分段</el-button>
                    <el-button link type="primary" size="small" @click="download(row)">下载原件</el-button>
                    <el-button link type="danger" size="small" @click="removeDoc(row)">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
              <el-empty v-if="!documents.length && !loading" description="暂无文档，上传一个 PDF 或 DOCX 试试" :image-size="55" />
            </el-tab-pane>

            <el-tab-pane label="语义检索" name="search">
              <div class="toolbar">
                <el-input v-model="query" placeholder="输入问题，如：一线城市住宿标准每晚不超过600元" style="flex: 1; min-width: 260px" @keyup.enter="doSearch" />
                <el-input-number v-model="topK" :min="1" :max="20" controls-position="right" style="width: 100px" title="Top-K" />
                <el-button type="primary" :loading="busy" @click="doSearch">检索</el-button>
              </div>
              <div v-for="(h, i) in hits" :key="i" class="hit-box">
                <div class="hit-head">
                  <el-tag size="small">#{{ i + 1 }} 片段 {{ h.segmentId }}</el-tag>
                  <span class="muted mono">重排分 {{ Number(h.rerankScore ?? h.score).toFixed(4) }} · 语义分 {{ Number(h.score).toFixed(4) }}</span>
                </div>
                <div class="hit-content">{{ h.content }}</div>
              </div>
              <el-empty v-if="!hits.length && searched" description="没有命中片段" :image-size="50" />
            </el-tab-pane>

            <el-tab-pane label="运维自检" name="ops">
              <div class="toolbar">
                <el-button :loading="busy" @click="embeddingTest">Embedding 自检</el-button>
                <el-button :loading="busy" type="warning" plain @click="rebuild">重建向量索引</el-button>
              </div>
              <pre v-if="opResult" class="json-view">{{ opResult }}</pre>
              <el-empty v-else description="点击上方按钮验证向量化与索引重建" :image-size="50" />
            </el-tab-pane>
          </el-tabs>
        </div>
      </el-col>
    </el-row>

    <!-- 新建知识库 -->
    <el-dialog v-model="addKnowledgeDialog" title="新建知识库" width="440px">
      <el-form :model="kbForm" label-width="90px">
        <el-form-item label="名称"><el-input v-model="kbForm.name" placeholder="如 差旅报销制度" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="kbForm.description" placeholder="可选" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addKnowledgeDialog = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="createKnowledge">创建</el-button>
      </template>
    </el-dialog>

    <!-- 上传文件 -->
    <el-dialog v-model="uploadDialog" title="上传文档到知识库" width="480px">
      <el-form label-width="90px">
        <el-form-item label="目标知识库">
          <el-select v-model="uploadKnowledgeId" placeholder="选择知识库" style="width: 100%">
            <el-option v-for="k in knowledgeList" :key="k.id" :label="k.name" :value="k.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="显示名称"><el-input v-model="uploadName" placeholder="留空则使用文件名" /></el-form-item>
        <el-form-item label="选择文件">
          <el-upload
            drag
            :auto-upload="false"
            :limit="1"
            accept=".pdf,.docx,.doc,.txt,.md"
            :on-change="onFileChange"
          >
            <el-icon style="font-size: 32px; color: var(--ma-primary)"><UploadFilled /></el-icon>
            <div>将文件拖到此处，或点击选择</div>
            <div class="muted" style="font-size: 12px">支持 PDF / DOCX / TXT / MD，原件存 MinIO</div>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="uploadDialog = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="uploadFile">上传并入库</el-button>
      </template>
    </el-dialog>

    <!-- 文本入库 -->
    <el-dialog v-model="textDialog" title="粘贴文本入库" width="520px">
      <el-form label-width="90px">
        <el-form-item label="目标知识库">
          <el-select v-model="textForm.knowledgeId" placeholder="选择知识库" style="width: 100%">
            <el-option v-for="k in knowledgeList" :key="k.id" :label="k.name" :value="k.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="文档名称"><el-input v-model="textForm.name" placeholder="如 差旅制度摘录" /></el-form-item>
        <el-form-item label="正文内容">
          <el-input v-model="textForm.content" type="textarea" :rows="8" placeholder="粘贴需要切片入库的文本" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="textDialog = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="addTextDoc">入库</el-button>
      </template>
    </el-dialog>

    <!-- 分段查看 -->
    <el-dialog v-model="segmentDialog" title="文档分段" width="640px">
      <div v-for="(seg, i) in segments" :key="i" class="hit-box">
        <div class="hit-head">
          <el-tag size="small">片段 {{ seg.id }}</el-tag>
          <span class="muted mono">{{ seg.contentLength }} 字 / {{ seg.tokens }} tokens</span>
        </div>
        <div class="hit-content">{{ seg.content }}</div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request, { getToken } from '@/utils/request'

const storage = ref<any>({})
const knowledgeList = ref<any[]>([])
const allDocuments = ref<any[]>([])
const documents = ref<any[]>([])
const knowledgeId = ref<number | null>(null)
const tab = ref('docs')
const loading = ref(false)
const busy = ref(false)
const query = ref('')
const topK = ref(5)
const hits = ref<any[]>([])
const searched = ref(false)
const opResult = ref('')
const segments = ref<any[]>([])
const segmentDialog = ref(false)

const addKnowledgeDialog = ref(false)
const kbForm = ref({ name: '', description: '' })
const uploadDialog = ref(false)
const uploadKnowledgeId = ref<number | null>(null)
const uploadName = ref('')
const uploadFileObj = ref<File | null>(null)
const textDialog = ref(false)
const textForm = ref<any>({ knowledgeId: null, name: '', content: '' })

function formatExtensions(v: any) {
  if (Array.isArray(v)) return v.join(' / ') || '-'
  return String(v || '-')
}

function kbName(id: number) {
  return knowledgeList.value.find(k => k.id === id)?.name || ('#' + id)
}

async function loadAll() {
  const [st, k, d] = await Promise.allSettled([
    request.get('/rag/storage/status'), request.get('/rag/knowledge'), request.get('/rag/documents')
  ])
  storage.value = st.status === 'fulfilled' ? (st.value.data || {}) : {}
  knowledgeList.value = k.status === 'fulfilled' ? (k.value.data || []) : []
  allDocuments.value = d.status === 'fulfilled' ? (d.value.data || []) : []
  filterDocs()
  if (!uploadKnowledgeId.value && knowledgeList.value.length) uploadKnowledgeId.value = knowledgeList.value[0].id
  if (!textForm.value.knowledgeId && knowledgeList.value.length) textForm.value.knowledgeId = knowledgeList.value[0].id
}

function filterDocs() {
  documents.value = knowledgeId.value
    ? allDocuments.value.filter(d => d.knowledgeId === knowledgeId.value)
    : allDocuments.value
}

async function selectKnowledge(id: number | null) {
  knowledgeId.value = id
  loading.value = true
  try {
    allDocuments.value = (await request.get('/rag/documents', { params: id ? { knowledgeId: id } : {} })).data || []
    filterDocs()
  } finally { loading.value = false }
}

async function createKnowledge() {
  busy.value = true
  try {
    await request.post('/rag/knowledge', null, { params: { name: kbForm.value.name, description: kbForm.value.description } })
    ElMessage.success('知识库已创建')
    addKnowledgeDialog.value = false
    kbForm.value = { name: '', description: '' }
    await loadAll()
  } finally { busy.value = false }
}

function onFileChange(file: any) {
  uploadFileObj.value = file.raw || null
}

async function uploadFile() {
  if (!uploadKnowledgeId.value) { ElMessage.warning('请选择知识库'); return }
  if (!uploadFileObj.value) { ElMessage.warning('请选择文件'); return }
  busy.value = true
  try {
    const fd = new FormData()
    fd.append('knowledgeId', String(uploadKnowledgeId.value))
    if (uploadName.value) fd.append('name', uploadName.value)
    fd.append('file', uploadFileObj.value)
    const res = await request.post('/rag/documents/upload', fd)
    ElMessage.success('上传成功，已解析并向量化：' + res.data?.name)
    uploadDialog.value = false
    uploadName.value = ''
    uploadFileObj.value = null
    await loadAll()
  } finally { busy.value = false }
}

async function addTextDoc() {
  busy.value = true
  try {
    await request.post('/rag/documents', textForm.value)
    ElMessage.success('文本已切片入库')
    textDialog.value = false
    textForm.value.content = ''
    textForm.value.name = ''
    await loadAll()
  } finally { busy.value = false }
}

function download(row: any) {
  const a = document.createElement('a')
  a.href = `/api/rag/documents/${row.id}/download?token=${encodeURIComponent(getToken())}`
  a.download = row.name || ('document-' + row.id)
  document.body.appendChild(a)
  a.click()
  a.remove()
}

async function removeDoc(row: any) {
  await ElMessageBox.confirm('删除后会同步清理 Qdrant 向量与 MinIO 原件，确定？', '提示', { type: 'warning' })
  await request.delete('/rag/documents/' + row.id)
  ElMessage.success('已删除')
  await loadAll()
}

async function showSegments(row: any) {
  segments.value = (await request.get(`/rag/documents/${row.id}/segments`)).data || []
  segmentDialog.value = true
}

async function doSearch() {
  if (!query.value.trim()) return
  busy.value = true
  searched.value = true
  try {
    const res = await request.get('/rag/search', {
      params: { query: query.value.trim(), topK: topK.value, knowledgeId: knowledgeId.value }
    })
    hits.value = res.data || []
  } finally { busy.value = false }
}

async function embeddingTest() {
  busy.value = true
  try {
    const res = await request.get('/rag/embedding-test', { params: { text: query.value || '测试 RAG 向量化' } })
    opResult.value = JSON.stringify(res.data, null, 2)
  } finally { busy.value = false }
}

async function rebuild() {
  await ElMessageBox.confirm('重建索引会重新向量化所有分段，确定继续？', '提示', { type: 'warning' })
  busy.value = true
  try {
    const res = await request.post('/rag/rebuild')
    opResult.value = JSON.stringify(res.data, null, 2)
    ElMessage.success('索引重建完成')
  } finally { busy.value = false }
}

onMounted(loadAll)
</script>

<style scoped>
.status-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 16px; font-size: 13px; }
.section-title { font-weight: 600; margin-bottom: 10px; }
.kb-item { display: flex; justify-content: space-between; align-items: center; padding: 9px 10px; border-radius: 6px; cursor: pointer; margin-bottom: 3px; }
.kb-item:hover { background: #f3f6fc; }
.kb-item.active { background: #e8f0fe; color: var(--ma-primary); font-weight: 600; }
.hit-box { border: 1px solid var(--ma-border); border-radius: 8px; padding: 12px 14px; margin-bottom: 10px; }
.hit-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; margin-bottom: 8px; font-size: 12px; }
.hit-content { white-space: pre-wrap; line-height: 1.7; color: var(--ma-text); }
</style>
