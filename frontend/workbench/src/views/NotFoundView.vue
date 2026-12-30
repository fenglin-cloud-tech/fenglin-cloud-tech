<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session } from '../store'

const route = useRoute()
const router = useRouter()
const target = computed(() => route.fullPath)

function backWorkbench() {
  router.push('/workbench')
}

function backApps() {
  router.push('/workbench/apps')
}
</script>

<template>
  <div
    style="min-height: 100vh; display: flex; align-items: center; justify-content: center; background: #f4f7fa;"
  >
    <div class="card" style="max-width: 560px; text-align: center; padding: 40px 32px;">
      <div style="font-size: 46px; font-weight: 700; color: #1f4e79;">404</div>
      <h1 style="font-size: 18px; margin: 12px 0;">页面不存在</h1>
      <p class="muted" style="font-size: 13px; line-height: 1.9;">
        访问路径 <code>{{ target }}</code> 未匹配任何工作台页面或已安装应用入口。
        请返回工作台或应用中心继续操作。
      </p>
      <div style="display: flex; gap: 10px; justify-content: center; margin-top: 22px;">
        <button class="btn primary" type="button" @click="backWorkbench">返回工作台</button>
        <button class="btn" type="button" @click="backApps">打开应用中心</button>
        <router-link v-if="!session.token" to="/login" class="btn" style="line-height: 2.1;">
          去登录
        </router-link>
      </div>
    </div>
  </div>
</template>
