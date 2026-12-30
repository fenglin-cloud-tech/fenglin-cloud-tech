<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { applyLogin } from '../store'

const router = useRouter()
const route = useRoute()
const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')
const adminUrl = import.meta.env.VITE_ADMIN_URL || `${location.protocol}//${location.hostname}:5174`

async function submit() {
  error.value = ''
  loading.value = true
  try {
    const data = await api.login(username.value, password.value, 'fl-work')
    applyLogin(data)
    // 未登录深链：登录后回到原目标页（选租户后继续跳转）
    const redirect = String(route.query.redirect || '')
    if (redirect && redirect.startsWith('/')) {
      sessionStorage.setItem('fl.redirect', redirect)
    }
    router.push('/tenants')
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-shell">
    <aside class="login-brand">
      <div>
        <div class="logo">丰麟云枢</div>
        <div class="sub">FENGLIN CLOUD HUB</div>
        <p style="margin-top: 28px; color: #cfe2f1; line-height: 1.9;">
          企业综合管理操作系统 / 企业数字化中枢
        </p>
      </div>
      <ul>
        <li>单一工作入口，聚合全部已订阅产品</li>
        <li>统一身份、统一待办、统一消息、统一搜索</li>
        <li>多租户原生隔离，管理端与用户端分离</li>
      </ul>
      <div style="color: var(--fl-color-text-inverse-muted); font-size: 12px;">P0 工程骨架 v0.1 · 本地开发环境</div>
    </aside>

    <main class="login-panel">
      <div class="login-box">
        <h1>登录统一工作台</h1>
        <p class="muted" style="margin: 6px 0 26px;">使用企业账号登录，进入后选择租户</p>

        <form @submit.prevent="submit">
          <div class="field">
            <label>账号</label>
            <input v-model="username" autocomplete="username" placeholder="请输入账号" />
          </div>
          <div class="field">
            <label>密码</label>
            <input v-model="password" type="password" autocomplete="current-password" placeholder="请输入密码" />
          </div>
          <div class="error">{{ error }}</div>
          <button class="btn primary" style="width: 100%;" :disabled="loading">
            {{ loading ? '登录中…' : '登录' }}
          </button>
        </form>

        <div class="demo">
          <div class="muted">演示账号与口令由本地启动脚本输出（仅开发环境使用）</div>
          <a :href="adminUrl">前往管理端（独立入口）→</a>
        </div>
      </div>
    </main>
  </div>
</template>
