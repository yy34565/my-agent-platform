<template>
  <div class="chat-wrap">
    <el-aside class="conv-panel">
      <div class="conv-head">
        <span>会话列表</span>
        <el-button type="primary" size="small" plain @click="createConversation">新建</el-button>
      </div>
      <div class="conv-list">
        <div
          v-for="c in conversations"
          :key="c.id"
          class="conv-item"
          :class="{ active: c.id === conversationId }"
          @click="selectConversation(c.id)"
          @dblclick="renameConversation(c)"
        >
          <span class="conv-title" :title="(c.title || ('会话 #' + c.id)) + '（双击重命名）'">{{ c.title || ('会话 #' + c.id) }}</span>
          <el-icon class="conv-edit" @click.stop="renameConversation(c)"><Edit /></el-icon>
          <el-icon class="conv-del" @click.stop="removeConversation(c.id)"><Delete /></el-icon>
        </div>
        <el-empty v-if="!conversations.length" description="暂无会话" :image-size="50" />
      </div>
    </el-aside>

    <div class="chat-main">
      <div class="chat-toolbar">
        <el-select v-model="modelId" placeholder="选择模型" style="width: 210px" filterable>
          <el-option v-for="m in models" :key="m.id" :label="m.name + ' (' + m.model + ')'" :value="m.id" />
        </el-select>
        <el-select v-model="knowledgeId" placeholder="不绑定知识库" clearable style="width: 190px">
          <el-option v-for="k in knowledgeList" :key="k.id" :label="k.name" :value="k.id" />
        </el-select>
        <el-switch v-model="useTools" active-text="启用 @Tool 工具" />
        <el-button size="small" plain @click="clearMessages">清空消息</el-button>
        <span class="muted" style="margin-left: auto; font-size: 12px">SSE 流式 · 15s 心跳保活 · Redis 短期记忆</span>
      </div>

      <div class="msg-list" ref="listRef">
        <div v-for="(msg, idx) in messages" :key="idx" class="msg-row" :class="msg.role">
          <div class="msg-avatar">{{ msg.role === 'user' ? '我' : 'AI' }}</div>
          <div class="msg-bubble">
            <div class="md-body" v-html="renderMd(msg.content)"></div>
            <div v-if="msg.ragHits?.length" class="rag-refs">
              <el-tag size="small" type="info" effect="plain">引用 {{ msg.ragHits.length }} 条知识片段</el-tag>
              <span v-for="(h, i) in msg.ragHits" :key="i" class="rag-snippet">
                [{{ i + 1 }}] 重排 {{ Number(h.rerankScore ?? h.score).toFixed(3) }} · {{ h.content?.slice(0, 60) }}…
              </span>
            </div>
          </div>
        </div>
        <el-empty v-if="!messages.length" description="选择一个模型，开始提问吧" :image-size="70" />
      </div>

      <div class="chat-input">
        <el-input
          v-model="input"
          type="textarea"
          :rows="3"
          resize="none"
          placeholder="输入问题，Enter 发送，Shift+Enter 换行；绑定知识库后回答会附带 [1] 引用"
          @keydown.enter="onKeydown"
        />
        <div class="input-actions">
          <el-button v-if="streaming" type="danger" plain size="small" @click="stopStream">停止生成</el-button>
          <el-button type="primary" :loading="streaming" @click="send">发送</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { marked } from 'marked'
import request from '@/utils/request'
import { openSse, SseFrame } from '@/utils/sse'

const conversations = ref<any[]>([])
const models = ref<any[]>([])
const knowledgeList = ref<any[]>([])
const conversationId = ref<number | null>(null)
const modelId = ref<number | null>(null)
const knowledgeId = ref<number | null>(null)
const useTools = ref(false)
const messages = ref<any[]>([])
const input = ref('')
const streaming = ref(false)
const listRef = ref()
let es: EventSource | null = null

function renderMd(text: string) {
  // DeepSeek 常输出 "###标题"（# 后无空格），CommonMark 要求标题符号后留空格，
  // 这里补一个空格，避免 "###" 被当成普通文本原样显示
  const normalized = (text || '').replace(/(^|\n)(#{1,6})(?=[^\s#])/g, '$1$2 ')
  return marked.parse(normalized, { async: false }) as string
}

function scrollBottom() {
  nextTick(() => { if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight })
}

async function loadBase() {
  const [m, k, c] = await Promise.allSettled([
    request.get('/models'), request.get('/rag/knowledge'), request.get('/conversations')
  ])
  models.value = m.status === 'fulfilled' ? (m.value.data || []) : []
  if (!modelId.value && models.value.length) {
    const preferred = models.value.find((x: any) => x.id === 3) || models.value[0]
    modelId.value = preferred.id
  }
  knowledgeList.value = k.status === 'fulfilled' ? (k.value.data || []) : []
  conversations.value = c.status === 'fulfilled' ? (c.value.data || []) : []
  if (!conversationId.value && conversations.value.length) {
    await selectConversation(conversations.value[0].id)
  }
}

async function createConversation() {
  const res = await request.post('/conversations', { title: '新对话', modelId: modelId.value })
  conversations.value.unshift(res.data)
  await selectConversation(res.data.id)
}

async function selectConversation(id: number) {
  stopStream()
  conversationId.value = id
  const res = await request.get(`/conversations/${id}/messages`)
  messages.value = (res.data || []).map((m: any) => ({
    role: m.type === 'user' ? 'user' : 'assistant',
    content: m.content || ''
  }))
  scrollBottom()
}

async function renameConversation(c: any) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt('给会话起个容易区分的名字', '重命名会话', {
      inputValue: c.title || '',
      inputPlaceholder: '例如：杭电机试复试准备',
      confirmButtonText: '保存',
      cancelButtonText: '取消'
    })
    value = (res.value || '').trim()
  } catch { return }
  if (!value) return
  await request.put(`/conversations/${c.id}/title`, { title: value })
  c.title = value
  ElMessage.success('会话已重命名')
}

async function removeConversation(id: number) {
  await ElMessageBox.confirm('删除会话会同步清理 Redis 短期记忆缓存，确定吗？', '提示', { type: 'warning' })
  await request.delete(`/conversations/${id}`)
  conversations.value = conversations.value.filter(c => c.id !== id)
  if (conversationId.value === id) {
    messages.value = []
    conversationId.value = conversations.value[0]?.id || null
    if (conversationId.value) await selectConversation(conversationId.value)
  }
}

function clearMessages() {
  messages.value = []
}

function onKeydown(e: any) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    send()
  }
}

function stopStream() {
  es?.close()
  es = null
  streaming.value = false
}

function send() {
  const q = input.value.trim()
  if (!q || streaming.value) return
  if (!modelId.value) { ElMessage.warning('请先选择模型'); return }
  if (!conversationId.value) {
    ElMessage.warning('请先新建或选择一个会话')
    return
  }

  input.value = ''
  const assistant = { role: 'assistant', content: '', ragHits: [] as any[] }
  messages.value.push({ role: 'user', content: q }, assistant)
  streaming.value = true
  scrollBottom()

  const params = new URLSearchParams({
    modelId: String(modelId.value),
    message: q,
    useTools: String(useTools.value),
    conversationId: String(conversationId.value)
  })
  if (knowledgeId.value) params.set('knowledgeId', String(knowledgeId.value))

  es = openSse('/api/chat/stream?' + params.toString(), (frame: SseFrame, source: EventSource) => {
    if (frame.type === 'heartbeat') return
    if (frame.type === 'rag') {
      try { assistant.ragHits = JSON.parse(frame.content) } catch { /* ignore */ }
    } else if (frame.type === 'message') {
      assistant.content += frame.content || ''
      scrollBottom()
    } else if (frame.type === 'error') {
      assistant.content += '\n\n[错误] ' + frame.content
      streaming.value = false
      source.close()
    } else if (frame.type === 'done') {
      streaming.value = false
      source.close()
      refreshConversations()
    }
  }, () => {
    const wasStreaming = streaming.value
    streaming.value = false
    if (wasStreaming && !assistant.content) {
      assistant.content = '[连接中断] 流式服务未响应，请重试'
      ElMessage.error('流式连接失败，请检查后端服务后重试')
    }
  })
}

async function refreshConversations() {
  try {
    const res = await request.get('/conversations')
    conversations.value = res.data || []
  } catch { /* ignore */ }
}

onMounted(loadBase)
</script>

<style scoped>
.chat-wrap { display: flex; height: 100%; }
.conv-panel { width: 236px; background: #fff; border-right: 1px solid var(--ma-border); display: flex; flex-direction: column; flex: 0 0 236px; }
.conv-head { padding: 14px 14px 10px; display: flex; justify-content: space-between; align-items: center; font-weight: 600; border-bottom: 1px solid var(--ma-border); }
.conv-list { flex: 1; overflow: auto; padding: 8px; }
.conv-item { display: flex; align-items: center; justify-content: space-between; gap: 6px; padding: 9px 10px; border-radius: 7px; cursor: pointer; margin-bottom: 2px; }
.conv-item:hover { background: #f3f6fc; }
.conv-item.active { background: #e8f0fe; color: var(--ma-primary); font-weight: 600; }
.conv-title { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; flex: 1; }
.conv-edit, .conv-del { opacity: 0; color: var(--ma-muted); }
.conv-item:hover .conv-edit, .conv-item:hover .conv-del { opacity: 1; }
.conv-edit:hover, .conv-del:hover { color: var(--ma-primary); }
.chat-main { flex: 1; display: flex; flex-direction: column; min-width: 0; }
.chat-toolbar { background: #fff; border-bottom: 1px solid var(--ma-border); padding: 10px 18px; display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.msg-list { flex: 1; overflow: auto; padding: 22px 28px; }
.msg-row { display: flex; gap: 12px; margin-bottom: 18px; }
.msg-row.user { flex-direction: row-reverse; }
.msg-avatar { width: 32px; height: 32px; border-radius: 8px; background: var(--ma-primary); color: #fff; display: flex; align-items: center; justify-content: center; font-size: 12px; font-weight: 700; flex: 0 0 32px; }
.msg-row.user .msg-avatar { background: #475569; }
.msg-bubble { max-width: 78%; background: #fff; border: 1px solid var(--ma-border); border-radius: 10px; padding: 12px 16px; }
.msg-row.user .msg-bubble { background: #eff6ff; border-color: #dbeafe; }
.rag-refs { margin-top: 10px; padding-top: 8px; border-top: 1px dashed var(--ma-border); display: flex; flex-direction: column; gap: 4px; }
.rag-snippet { font-size: 12px; color: var(--ma-muted); }
.chat-input { background: #fff; border-top: 1px solid var(--ma-border); padding: 12px 18px; }
.input-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
</style>
