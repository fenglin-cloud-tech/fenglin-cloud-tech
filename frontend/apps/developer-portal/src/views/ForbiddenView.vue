<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const required = computed(() => {
  const raw = route.query.perm ?? route.meta.perm
  if (Array.isArray(raw)) return raw.join(' / ')
  return raw ? String(raw) : ''
})

async function relogin() {
  await auth.logout()
  ElMessage.success('已退出登录，请重新登录以刷新权限')
  router.replace({ name: 'login' })
}
</script>

<template>
  <div class="forbidden">
    <el-result icon="warning" title="403 · 无权访问此页面" sub-title="当前账号缺少开放平台权限点，页面数据未加载。">
      <template #extra>
        <p v-if="required" class="forbidden__perm">缺少权限点：<code>{{ required }}</code></p>
        <p class="forbidden__hint">
          下一步：联系平台管理员为你的账号授予对应的开放平台权限（应用查看、调用日志或配额权限）；授权后重新登录即可生效。
          需要了解接入流程可先查看「接入指引」。
        </p>
        <div class="forbidden__actions">
          <el-button type="primary" @click="router.replace('/apps')">返回我的应用</el-button>
          <el-button @click="router.replace('/guide')">查看接入指引</el-button>
          <el-button text @click="relogin">重新登录</el-button>
        </div>
      </template>
    </el-result>
  </div>
</template>

<style scoped>
.forbidden {
  padding: 32px 16px;
}
.forbidden__perm {
  margin: 0 0 8px;
  color: #55637a;
  font-size: 13px;
}
.forbidden__perm code {
  padding: 2px 6px;
  border-radius: 6px;
  background: #eef3ff;
  color: #1f5eff;
}
.forbidden__hint {
  max-width: 560px;
  margin: 0 auto 18px;
  color: #8b98ac;
  font-size: 12px;
  line-height: 1.8;
}
.forbidden__actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}
</style>
