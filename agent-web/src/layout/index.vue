<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '224px'" class="aside">
      <div class="brand" @click="router.push('/dashboard')">
        <div class="brand-logo">A</div>
        <div v-if="!collapsed" class="brand-text">
          <div class="brand-title">My Agent</div>
          <div class="brand-sub">自主智能体管理平台</div>
        </div>
      </div>
      <el-menu
        :default-active="route.path"
        :collapse="collapsed"
        :collapse-transition="false"
        router
        class="menu"
      >
        <el-menu-item index="/dashboard">
          <el-icon><Odometer /></el-icon><span>概览</span>
        </el-menu-item>
        <el-sub-menu index="ai">
          <template #title><el-icon><ChatDotRound /></el-icon><span>AI 对话与能力</span></template>
          <el-menu-item index="/chat">AI 对话工作台</el-menu-item>
          <el-menu-item index="/models">模型配置</el-menu-item>
          <el-menu-item index="/tools">@Tool 工具</el-menu-item>
          <el-menu-item index="/skills">Markdown 技能</el-menu-item>
        </el-sub-menu>
        <el-sub-menu index="agent">
          <template #title><el-icon><Aim /></el-icon><span>自主智能体</span></template>
          <el-menu-item index="/react">ReAct 执行</el-menu-item>
          <el-menu-item index="/graph">工作流图引擎</el-menu-item>
          <el-menu-item index="/mcp">MCP 集成</el-menu-item>
        </el-sub-menu>
        <el-menu-item index="/knowledge">
          <el-icon><Collection /></el-icon><span>RAG 知识库</span>
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-icon class="fold-btn" @click="collapsed = !collapsed"><Fold v-if="!collapsed" /><Expand v-else /></el-icon>
          <span class="header-title">{{ route.meta.title || 'My Agent' }}</span>
        </div>
        <div class="header-right">
          <el-tag type="success" size="small" effect="plain">Spring Boot · WebFlux</el-tag>
          <el-dropdown @command="onCommand">
            <span class="user-chip">
              <el-icon><UserFilled /></el-icon>
              <span>{{ user?.nickname || user?.username || 'admin' }}</span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="legacy">打开旧版静态页</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import request, { clearToken } from '@/utils/request'

const route = useRoute()
const router = useRouter()
const collapsed = ref(false)
const user = ref<any>(null)

async function loadUser() {
  try {
    const res = await request.get('/auth/get-info')
    user.value = res.data
  } catch {
    // ignore
  }
}

async function onCommand(cmd: string) {
  if (cmd === 'legacy') {
    window.open('/legacy/index.html', '_blank')
  } else if (cmd === 'logout') {
    try {
      await ElMessageBox.confirm('退出后当前令牌将立即失效，确定继续？', '退出登录', { type: 'warning' })
    } catch {
      return
    }
    try { await request.post('/auth/logout') } catch { /* ignore */ }
    clearToken()
    router.push('/login')
  }
}

onMounted(loadUser)
</script>

<style scoped>
.layout { height: 100%; }
.aside { background: #fff; border-right: 1px solid var(--ma-border); transition: width .2s; }
.brand { height: 62px; display: flex; align-items: center; gap: 10px; padding: 0 16px; border-bottom: 1px solid var(--ma-border); cursor: pointer; }
.brand-logo { width: 34px; height: 34px; border-radius: 9px; background: var(--ma-primary); color: #fff; font-weight: 700; font-size: 19px; display: flex; align-items: center; justify-content: center; flex: 0 0 34px; }
.brand-title { font-weight: 700; font-size: 16px; line-height: 1.2; }
.brand-sub { color: var(--ma-muted); font-size: 11px; margin-top: 2px; }
.menu { border-right: none; padding: 8px 0; }
.header { height: 62px; background: #fff; border-bottom: 1px solid var(--ma-border); display: flex; align-items: center; justify-content: space-between; padding: 0 20px; }
.header-left, .header-right { display: flex; align-items: center; gap: 14px; }
.fold-btn { font-size: 18px; cursor: pointer; color: var(--ma-muted); }
.header-title { font-size: 16px; font-weight: 600; }
.user-chip { display: flex; align-items: center; gap: 6px; cursor: pointer; color: var(--ma-text); }
.main { padding: 0; overflow: auto; background: var(--ma-bg); }
</style>
