<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User, OfficeBuilding } from '@element-plus/icons-vue'
import { authApi } from '@fenglin/api-client'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const form = reactive({ tenant_code: 'fenglin', username: '', password: '' })
const loading = ref(false)
const error = ref('')

// PLAT-22 忘记密码：SMTP 未配置时后端返回 UNAVAILABLE，提示联系管理员生成一次性链接
const forgotVisible = ref(false)
const forgotLoading = ref(false)
const forgotForm = reactive({ tenant_code: 'fenglin', username: '' })
const forgotResult = ref<{ channel: string; message: string } | null>(null)

function openForgot() {
  forgotForm.tenant_code = form.tenant_code || 'fenglin'
  forgotForm.username = form.username
  forgotResult.value = null
  forgotVisible.value = true
}

async function submitForgot() {
  if (!forgotForm.tenant_code || !forgotForm.username) {
    ElMessage.warning('请填写租户编码与账号')
    return
  }
  forgotLoading.value = true
  try {
    forgotResult.value = await authApi.forgotPassword({
      tenant_code: forgotForm.tenant_code.trim(),
      username: forgotForm.username.trim(),
    })
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    forgotLoading.value = false
  }
}

async function submit() {
  if (!form.tenant_code || !form.username || !form.password) {
    error.value = '租户编码、账号、密码均为必填'
    return
  }
  loading.value = true
  error.value = ''
  try {
    await auth.login({ ...form })
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/overview'
    await router.replace(redirect)
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <section class="login-brand-panel" aria-hidden="true">
      <div class="brand-line">
        <span class="brand-mark">丰</span>
        <div>
          <strong>丰麟云枢</strong>
          <small>Fenglin Cloud Hub · 企业综合管理系统</small>
        </div>
      </div>
      <div class="brand-hero">
        <p class="brand-kicker">员工门户</p>
        <h1>客户增长、协作办公<br />与个人事务的一体化入口</h1>
        <p class="brand-desc">
          统一汇聚线索、客户、商机、合同、协作与人事财务待办，让每一位员工在同一处完成日常工作。
        </p>
      </div>
      <p class="brand-foot">等保三级安全标准 · 全链路审计留痕</p>
    </section>

    <section class="login-panel">
      <div class="login-card">
        <header class="login-card__head">
          <h2>账号登录</h2>
          <p>使用企业分配的账号登录丰麟云枢员工门户</p>
        </header>

        <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" class="login-error" />

        <el-form label-position="top" class="login-form" @submit.prevent="submit">
          <el-form-item label="租户编码">
            <el-input v-model="form.tenant_code" placeholder="如 fenglin" :prefix-icon="OfficeBuilding" />
          </el-form-item>
          <el-form-item label="用户名">
            <el-input v-model="form.username" placeholder="请输入用户名" autocomplete="username" :prefix-icon="User" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请输入密码"
              autocomplete="current-password"
              :prefix-icon="Lock"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" :loading="loading" class="login-submit" @click="submit">登 录</el-button>
          <div class="login-actions">
            <span>忘记密码？</span>
            <el-link type="primary" :underline="false" @click="openForgot">找回登录口令</el-link>
          </div>
        </el-form>

        <p class="login-tip">权限由后端返回，无权限的操作会提示真实错误；登录行为将写入审计日志。</p>
      </div>
      <p class="login-copyright">© 2026 丰麟云枢 · 企业综合管理系统</p>
    </section>

    <el-dialog v-model="forgotVisible" title="找回登录口令" width="420px">
      <el-alert
        v-if="forgotResult"
        :type="forgotResult.channel === 'UNAVAILABLE' ? 'warning' : 'success'"
        :closable="false"
        show-icon
        :title="forgotResult.message"
        style="margin-bottom: 12px"
      />
      <el-alert
        v-else
        type="info"
        :closable="false"
        show-icon
        title="提交后如账号存在且绑定邮箱，重置链接会发送至邮箱；未配置邮件通道时请联系管理员生成一次性链接。"
        style="margin-bottom: 12px"
      />
      <el-form label-position="top" @submit.prevent="submitForgot">
        <el-form-item label="租户编码">
          <el-input v-model="forgotForm.tenant_code" placeholder="如 fenglin" />
        </el-form-item>
        <el-form-item label="账号">
          <el-input v-model="forgotForm.username" placeholder="用户名" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="forgotVisible = false">关闭</el-button>
        <el-button type="primary" :loading="forgotLoading" @click="submitForgot">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.login-page {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  min-height: 100vh;
  background: #f5f5f5;
}
.login-brand-panel {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 44px 56px 40px;
  background:
    radial-gradient(680px 420px at 82% 8%, rgba(255, 255, 255, 0.16), transparent 62%),
    linear-gradient(135deg, #1a73e8 0%, #0d47a1 100%);
  color: #fff;
  overflow: hidden;
}
.login-brand-panel::after {
  content: '';
  position: absolute;
  right: -120px;
  bottom: -160px;
  width: 460px;
  height: 460px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 50%;
  box-shadow:
    0 0 0 46px rgba(255, 255, 255, 0.04),
    0 0 0 96px rgba(255, 255, 255, 0.03);
}
.brand-line {
  display: flex;
  align-items: center;
  gap: 12px;
  position: relative;
  z-index: 1;
}
.brand-mark {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 8px;
  background: #fff;
  color: #1a73e8;
  font-size: 20px;
  font-weight: 700;
}
.brand-line strong {
  display: block;
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 0.02em;
}
.brand-line small {
  display: block;
  margin-top: 2px;
  color: rgba(255, 255, 255, 0.72);
  font-size: 11px;
}
.brand-hero {
  position: relative;
  z-index: 1;
  max-width: 520px;
}
.brand-kicker {
  margin: 0 0 14px;
  color: rgba(255, 255, 255, 0.72);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.18em;
}
.brand-hero h1 {
  margin: 0 0 18px;
  color: #fff;
  font-size: clamp(26px, 3vw, 36px);
  font-weight: 600;
  line-height: 1.38;
  letter-spacing: 0.01em;
}
.brand-desc {
  margin: 0;
  color: rgba(255, 255, 255, 0.78);
  font-size: 14px;
  line-height: 1.85;
}
.brand-foot {
  position: relative;
  z-index: 1;
  margin: 0;
  color: rgba(255, 255, 255, 0.6);
  font-size: 12px;
}
.login-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 24px 24px;
}
.login-card {
  width: 100%;
  max-width: 440px;
  padding: 32px;
  background: #fff;
  border: 1px solid var(--fl-color-border);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
}
.login-card__head h2 {
  margin: 0 0 6px;
  color: var(--fl-color-text-primary);
  font-size: 24px;
  font-weight: 600;
}
.login-card__head p {
  margin: 0 0 24px;
  color: var(--fl-color-text-secondary);
  font-size: 14px;
}
.login-error {
  margin-bottom: 16px;
}
.login-form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  color: var(--fl-color-text-secondary);
  font-size: 13px;
  font-weight: 500;
}
.login-form :deep(.el-input__wrapper) {
  min-height: 38px;
}
.login-submit {
  width: 100%;
  height: 38px;
  margin-top: 4px;
  font-size: 14px;
  letter-spacing: 0.08em;
}
.login-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  margin-top: 12px;
  color: var(--fl-color-text-tertiary);
  font-size: 12px;
}
.login-tip {
  margin: 22px 0 0;
  padding-top: 16px;
  border-top: 1px solid var(--fl-color-line-soft);
  color: var(--fl-color-text-tertiary);
  font-size: 12px;
  line-height: 1.7;
}
.login-copyright {
  margin: 18px 0 0;
  color: #9e9e9e;
  font-size: 11px;
}

@media (max-width: 900px) {
  .login-page {
    grid-template-columns: 1fr;
  }
  .login-brand-panel {
    padding: 28px 24px 32px;
  }
  .brand-hero h1 {
    font-size: 24px;
  }
  .brand-hero,
  .brand-foot {
    margin-top: 28px;
  }
  .login-panel {
    padding: 24px 16px 32px;
  }
}
@media (max-width: 520px) {
  .login-brand-panel {
    padding: 22px 18px 26px;
  }
  .brand-hero h1 {
    margin-bottom: 10px;
    font-size: 20px;
  }
  .brand-desc {
    font-size: 13px;
  }
  .brand-foot {
    display: none;
  }
  .login-card {
    padding: 22px 18px;
  }
}
</style>
