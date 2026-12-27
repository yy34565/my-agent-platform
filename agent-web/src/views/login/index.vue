<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-brand">
        <div class="login-logo">A</div>
        <div>
          <h1>My Agent</h1>
          <p>自主智能体开发与管理平台</p>
        </div>
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="账号" prop="username">
          <el-input v-model="form.username" size="large" placeholder="请输入账号" :prefix-icon="User" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" size="large" type="password" show-password placeholder="请输入密码" :prefix-icon="Lock" />
        </el-form-item>
        <el-button type="primary" size="large" class="login-btn" :loading="loading" @click="submit">登 录</el-button>
      </el-form>
      <div class="login-tip">默认账号 <b>admin</b> / <b>123456</b> · JWT 12 小时有效，登出即写 Redis 黑名单</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { User, Lock } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import request, { setToken } from '@/utils/request'
import { normalizeRedirect } from '@/router'

const router = useRouter()
const route = useRoute()
const formRef = ref()
const loading = ref(false)
const form = ref({ username: 'admin', password: '123456' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  await formRef.value?.validate()
  loading.value = true
  try {
    const res = await request.post('/auth/login', form.value)
    setToken(res.data.token)
    localStorage.setItem('admin_user', JSON.stringify(res.data))
    ElMessage.success('登录成功')
    router.push(normalizeRedirect(route.query.redirect))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page { height: 100%; display: flex; align-items: center; justify-content: center; background: linear-gradient(135deg, #eef4ff 0%, #f8fafc 55%, #e8f0fe 100%); }
.login-card { width: 400px; background: #fff; border: 1px solid var(--ma-border); border-radius: 14px; padding: 34px 36px; box-shadow: 0 12px 40px rgba(37, 99, 235, .08); }
.login-brand { display: flex; align-items: center; gap: 14px; margin-bottom: 28px; }
.login-logo { width: 46px; height: 46px; border-radius: 12px; background: var(--ma-primary); color: #fff; font-size: 26px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.login-brand h1 { margin: 0; font-size: 22px; }
.login-brand p { margin: 3px 0 0; color: var(--ma-muted); font-size: 12px; }
.login-btn { width: 100%; margin-top: 6px; }
.login-tip { margin-top: 18px; text-align: center; color: var(--ma-muted); font-size: 12px; }
</style>
