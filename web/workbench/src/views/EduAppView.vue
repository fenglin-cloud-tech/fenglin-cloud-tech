<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { session } from '../store'

const router = useRouter()
const container = ref(null)
const error = ref('')
const loading = ref(true)
let moduleRef = null

const devModuleUrl = 'http://localhost:5189/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_EDU_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.origin}/micro/edu/edu-app.js`)
const apiBase = import.meta.env.VITE_API_BASE || location.origin

onMounted(async () => {
  try {
    moduleRef = await import(/* @vite-ignore */ moduleUrl)
    loading.value = false
    await nextTick()
    moduleRef.mount(container.value, {
      token: session.token,
      apiBase,
      tenantId: session.tenantId,
      tenantName: session.tenantName,
      userName: session.user?.displayName || '',
      permissions: session.permissions,
      roles: session.roles
    })
  } catch (e) {
    error.value = `教育应用加载失败：${e.message}。请确认教育应用已在 5189 端口启动。`
    loading.value = false
  }
})

onBeforeUnmount(() => {
  try {
    moduleRef?.unmount(container.value)
  } catch {
    // 忽略卸载异常
  }
})
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 教育</div>
      <div class="who">
        <span>{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench')">返回工作台</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>丰麟云教育·招生学籍教务收费</h1>
          <p class="muted" style="margin-top: 8px;">
            招生、学籍、教务与教育收费四段闭环，由工作台按应用清单装载；全程复用同一登录态，无二次登录。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载业务应用…</div>
      </div>
      <p v-if="error" class="error" style="margin-top: 14px;">{{ error }}</p>
    </div>
  </div>
</template>
