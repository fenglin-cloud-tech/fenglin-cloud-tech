<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'

const route = useRoute()
const router = useRouter()
const token = computed(() => String(route.query.token || ''))
const password = ref('')
const confirm = ref('')
const loading = ref(false)
const error = ref('')
const done = ref(false)

async function submit() {
  error.value = ''
  if (!token.value) {
    error.value = '激活链接缺少令牌，请向管理员重新获取'
    return
  }
  if (password.value !== confirm.value) {
    error.value = '两次输入的口令不一致'
    return
  }
  loading.value = true
  try {
    await api.activate(token.value, password.value)
    done.value = true
  } catch (e) {
    error.value = e.message || '激活失败，请确认链接未过期'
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
        <li>一次性激活链接，24 小时内有效</li>
        <li>首次设置口令须满足等保强度基线</li>
        <li>激活后使用账号口令登录并选择租户</li>
      </ul>
    </aside>

    <main class="login-panel">
      <div class="login-box">
        <template v-if="done">
          <h1>激活成功</h1>
          <p class="muted" style="margin: 8px 0 24px;">口令已设置，请使用新口令登录统一工作台。</p>
          <button class="btn primary" style="width: 100%;" type="button" @click="router.push('/login')">
            前往登录
          </button>
        </template>

        <template v-else>
          <h1>激活租户管理员账号</h1>
          <p class="muted" style="margin: 6px 0 22px;">
            设置首次登录口令（至少 12 位，含大写、小写、数字、特殊字符中至少 3 类，且不含账号名）
          </p>
          <div v-if="!token" class="error">激活链接缺少令牌，请向管理员重新获取</div>
          <form @submit.prevent="submit">
            <div class="field">
              <label>新口令</label>
              <input v-model="password" type="password" autocomplete="new-password" placeholder="请输入新口令" />
            </div>
            <div class="field">
              <label>确认口令</label>
              <input v-model="confirm" type="password" autocomplete="new-password" placeholder="请再次输入新口令" />
            </div>
            <div class="error">{{ error }}</div>
            <button class="btn primary" style="width: 100%;" :disabled="loading || !token">
              {{ loading ? '激活中…' : '激活并设置口令' }}
            </button>
          </form>
        </template>

        <div class="demo">
          <router-link to="/login">← 返回登录</router-link>
        </div>
      </div>
    </main>
  </div>
</template>
