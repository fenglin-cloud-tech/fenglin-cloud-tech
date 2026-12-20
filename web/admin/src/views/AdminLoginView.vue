<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, USING_MOCK } from '../api'
import { applyLogin } from '../store'

const router = useRouter()
const username = ref(USING_MOCK ? 'platformadmin' : '')
const password = ref(USING_MOCK ? 'demo1234' : '')
const code = ref('')
const newPassword = ref('')
const loading = ref(false)
const error = ref('')
const stage = ref('credentials')
const mfaToken = ref('')
const enroll = ref(null)
const passwordTicket = ref('')
const workbenchUrl = `${location.protocol}//${location.hostname}:5173`

async function submit() {
  error.value = ''
  loading.value = true
  try {
    if (stage.value === 'password') {
      await api.changePassword(passwordTicket.value, password.value, newPassword.value)
      stage.value = 'credentials'
      password.value = ''
      newPassword.value = ''
      error.value = '口令已更新，请使用新口令重新登录'
      return
    }
    if (stage.value === 'mfa') {
      const data = await api.mfaVerify(null, mfaToken.value, code.value)
      // 动态口令通过后才可能要求改密（首次登录/口令超过最长使用期）：不得绕过 MFA
      if (data.passwordChangeRequired) {
        passwordTicket.value = data.passwordChangeToken
        stage.value = 'password'
        code.value = ''
        return
      }
      applyLogin(data)
      router.push('/dashboard')
      return
    }
    if (stage.value === 'enroll') {
      await api.mfaActivate(null, mfaToken.value, code.value)
      // 绑定完成后重新走一次登录，取得动态口令挑战
      await loginWithPassword()
      return
    }
    await loginWithPassword()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function loginWithPassword() {
  const data = await api.login(username.value, password.value)
  if (data.passwordChangeRequired) {
    passwordTicket.value = data.passwordChangeToken
    stage.value = 'password'
    return
  }
  if (data.mfaRequired) {
    mfaToken.value = data.mfaToken
    if (data.mfaEnrollmentRequired) {
      enroll.value = await api.mfaEnroll(null, data.mfaToken)
      stage.value = 'enroll'
    } else {
      stage.value = 'mfa'
    }
    return
  }
  applyLogin(data)
  router.push('/dashboard')
}
</script>

<template>
  <div class="login-wrap">
    <div class="login-box">
      <span class="badge">管理端 · 独立部署单元</span>
      <h1 style="font-size: 22px;">丰麟云枢 运营管理端</h1>
      <p class="muted" style="font-size: 13px; margin: 8px 0 22px;">
        平台三员（系统 / 安全 / 审计管理员）强制动态口令；三类控制台入口相互独立。
      </p>
      <p v-if="USING_MOCK" class="mock-login-hint">
        演示模式：本地 mock 已启用，任意账号密码可直接进入，计费数据为设计文档对应字段的演示数据。
      </p>
      <form @submit.prevent="submit">
        <template v-if="stage === 'credentials'">
          <div class="field">
            <label>管理员账号</label>
            <input v-model="username" autocomplete="username" />
          </div>
          <div class="field">
            <label>密码</label>
            <input v-model="password" type="password" autocomplete="current-password" />
          </div>
        </template>

        <template v-else-if="stage === 'mfa'">
          <div class="field">
            <label>动态验证码（6 位）</label>
            <input v-model="code" inputmode="numeric" autocomplete="one-time-code" />
          </div>
        </template>

        <template v-else-if="stage === 'enroll'">
          <div class="field">
            <label>首次绑定：将下方密钥加入认证器 App</label>
            <code style="word-break: break-all; font-size: 12px;">{{ enroll?.secret }}</code>
          </div>
          <div class="field">
            <label>输入 App 生成的 6 位验证码完成绑定</label>
            <input v-model="code" inputmode="numeric" autocomplete="one-time-code" />
          </div>
          <p class="muted" style="font-size: 11px;">
            恢复码（仅显示一次，请离线保存）：{{ (enroll?.recoveryCodes || []).join(' ') }}
          </p>
        </template>

        <template v-else-if="stage === 'password'">
          <div class="field">
            <label>当前口令</label>
            <input v-model="password" type="password" autocomplete="current-password" />
          </div>
          <div class="field">
            <label>新口令（≥12 位，至少 3 类字符）</label>
            <input v-model="newPassword" type="password" autocomplete="new-password" />
          </div>
        </template>

        <div class="error">{{ error }}</div>
        <button class="btn primary" style="width: 100%;" :disabled="loading">
          {{ loading ? '处理中…' : stage === 'enroll' ? '完成绑定并登录' : stage === 'password' ? '更新口令' : '登录管理端' }}
        </button>
      </form>
      <p style="font-size: 12px; margin-top: 18px;" class="muted">
        初始账号与激活令牌由交付人员单独提供，首次登录须完成口令设置与动态口令绑定。
      </p>
      <a :href="workbenchUrl" style="font-size: 13px; color: var(--teal);">← 返回用户端工作台</a>
    </div>
  </div>
</template>
