<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, OfficeBuilding, User, Key } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { authApi, type MfaEnrollmentView } from '@/api'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const form = reactive({
  tenant_code: 'fenglin',
  username: 'admin',
  password: '',
})
const loading = ref(false)
const error = ref('')

type Step = 'password' | 'mfa' | 'enroll'
const step = ref<Step>('password')
const mfaToken = ref('')
const code = ref('')
const method = ref<'TOTP' | 'RECOVERY_CODE'>('TOTP')
const enrollment = ref<MfaEnrollmentView | null>(null)
const recoveryCodes = ref<string[]>([])
const recoveryDialog = ref(false)

const stepTitle = computed(() => {
  if (step.value === 'enroll') return '绑定动态口令'
  if (step.value === 'mfa') return '二次验证'
  return '管理端登录'
})
const stepHint = computed(() => {
  if (step.value === 'enroll') return '该账号属于强制 MFA 范围，请先用认证器完成绑定。'
  if (step.value === 'mfa') return '请输入认证器中的 6 位动态码，或改用一次性恢复码。'
  return '使用平台/租户管理员账号登录，客户端类型固定为 ADMIN。'
})

async function submit() {
  if (step.value === 'enroll') return confirmEnrollment()
  if (step.value === 'mfa') return submitMfa()
  return submitPassword()
}

async function submitPassword() {
  if (!form.tenant_code || !form.username || !form.password) {
    error.value = '请输入租户编码、用户名与密码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const result = await auth.loginMfaAware({ ...form, client_type: 'ADMIN' })
    if (result.kind === 'token') {
      await finishLogin()
      return
    }
    mfaToken.value = result.mfaToken
    code.value = ''
    method.value = 'TOTP'
    if (result.enrollmentRequired) {
      step.value = 'enroll'
      await beginEnrollment()
    } else {
      step.value = 'mfa'
    }
  } catch (err) {
    error.value = (err as Error).message
  } finally {
    loading.value = false
  }
}

async function beginEnrollment() {
  loading.value = true
  error.value = ''
  try {
    enrollment.value = await authApi.mfaEnroll(mfaToken.value)
    code.value = ''
  } catch (err) {
    error.value = (err as Error).message
  } finally {
    loading.value = false
  }
}

async function confirmEnrollment() {
  if (!/^\d{6}$/.test(code.value)) {
    error.value = '请输入 6 位动态码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const result = await authApi.mfaConfirm(code.value, mfaToken.value)
    recoveryCodes.value = result.recovery_codes
    recoveryDialog.value = true
    ElMessage.success('MFA 绑定成功')
  } catch (err) {
    error.value = (err as Error).message
  } finally {
    loading.value = false
  }
}

async function continueAfterEnroll() {
  recoveryDialog.value = false
  step.value = 'password'
  await submitPassword()
}

async function submitMfa() {
  if (!code.value.trim()) {
    error.value = method.value === 'TOTP' ? '请输入 6 位动态码' : '请输入恢复码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    await auth.completeMfaLogin(mfaToken.value, code.value.trim(), method.value)
    await finishLogin()
  } catch (err) {
    error.value = (err as Error).message
  } finally {
    loading.value = false
  }
}

async function finishLogin() {
  ElMessage.success('登录成功')
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/overview'
  await router.replace(redirect)
}

function switchMethod() {
  method.value = method.value === 'TOTP' ? 'RECOVERY_CODE' : 'TOTP'
  code.value = ''
  error.value = ''
}

async function copyText(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择文本复制')
  }
}

function backToPassword() {
  step.value = 'password'
  code.value = ''
  error.value = ''
}
</script>

<template>
  <div class="login-page">
    <section class="login-hero">
      <div class="login-hero__brand">
        <span class="login-logo">丰</span>
        <span>丰麟云枢 · 中台管理台</span>
      </div>
      <div class="login-hero__content">
        <h1>一个入口，管理 13 个中台能力</h1>
        <p>租户、身份权限、流程、消息、文件、审计、搜索、开放平台、报表、低代码、AI 与网关治理。</p>
        <ul>
          <li>统一登录与令牌刷新（对接 auth 服务真实接口）</li>
          <li>租户上下文、菜单与按钮级权限码收敛</li>
          <li>平台运维强制动态口令，审计 fail-closed</li>
        </ul>
      </div>
      <div class="login-hero__footer">丰麟云枢 · 0 到 1 建设方案 P3 前端</div>
    </section>

    <section class="login-panel">
      <div class="login-card">
        <h2>{{ stepTitle }}</h2>
        <p class="fl-muted">{{ stepHint }}</p>

        <el-alert v-if="error" type="error" :closable="false" show-icon class="login-error" :title="error" />

        <el-form v-if="step === 'password'" label-position="top" @submit.prevent="submit">
          <el-form-item label="租户编码">
            <el-input v-model="form.tenant_code" :prefix-icon="OfficeBuilding" placeholder="例如 fenglin" />
          </el-form-item>
          <el-form-item label="用户名">
            <el-input v-model="form.username" :prefix-icon="User" placeholder="管理员用户名" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              :prefix-icon="Lock"
              placeholder="登录密码"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" class="login-submit" :loading="loading" @click="submit">登录</el-button>
        </el-form>

        <el-form v-else-if="step === 'mfa'" label-position="top" @submit.prevent="submit">
          <el-form-item :label="method === 'TOTP' ? '动态验证码' : '恢复码'">
            <el-input
              v-model="code"
              :maxlength="method === 'TOTP' ? 6 : 9"
              :placeholder="method === 'TOTP' ? '认证器 6 位数字' : '例如 ABCD-EFGH'"
              :prefix-icon="Key"
              autofocus
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" class="login-submit" :loading="loading" @click="submit">
            {{ method === 'TOTP' ? '验证并登录' : '使用恢复码登录' }}
          </el-button>
          <div class="login-links">
            <el-button link type="primary" @click="switchMethod">
              {{ method === 'TOTP' ? '使用一次性恢复码' : '使用动态验证码' }}
            </el-button>
            <el-button link @click="backToPassword">返回账号密码登录</el-button>
          </div>
        </el-form>

        <div v-else class="enroll-panel">
          <el-alert
            type="warning"
            :closable="false"
            show-icon
            title="平台运维账号必须绑定 MFA 后才能登录"
            description="请用支持 TOTP 的认证器（如飞书、Google Authenticator、1Password）扫描或手动录入密钥。"
          />
          <template v-if="enrollment">
            <div class="enroll-secret">
              <div class="enroll-secret__label">手动录入密钥</div>
              <div class="enroll-secret__value">
                <code>{{ enrollment.secret }}</code>
                <el-button link type="primary" @click="copyText(enrollment.secret)">复制</el-button>
              </div>
            </div>
            <el-form label-position="top" @submit.prevent="submit">
              <el-form-item label="认证器当前 6 位动态码">
                <el-input
                  v-model="code"
                  maxlength="6"
                  placeholder="000000"
                  :prefix-icon="Key"
                  autofocus
                  @keyup.enter="submit"
                />
              </el-form-item>
              <el-button type="primary" class="login-submit" :loading="loading" @click="submit">
                确认绑定
              </el-button>
            </el-form>
          </template>
          <el-skeleton v-else :rows="3" animated />
        </div>

        <div class="login-note">
          <strong>接口说明</strong>
          <span>POST /api/hub/v1/sso/login → access_token 或 mfa_token</span>
          <span>POST /api/hub/v1/sso/mfa:verify → access_token / refresh_token</span>
          <span>GET /api/hub/v1/sso/userinfo → permissions / tenant_id</span>
        </div>
      </div>
    </section>

    <el-dialog v-model="recoveryDialog" title="保存恢复码" width="560px" :close-on-click-modal="false"
      :show-close="false">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="恢复码只显示一次"
        description="每个恢复码只能使用一次。请立即保存到安全位置，关闭后无法再次查看。"
      />
      <div class="recovery-grid">
        <code v-for="item in recoveryCodes" :key="item">{{ item }}</code>
      </div>
      <template #footer>
        <el-button type="primary" @click="continueAfterEnroll">我已保存，继续登录</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.login-page {
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  min-height: 100vh;
  background: var(--fl-color-bg);
}
.login-hero {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 48px;
  color: var(--fl-color-text-primary);
  background:
    radial-gradient(circle at 16% 14%, rgba(31, 94, 255, 0.18), transparent 42%),
    radial-gradient(circle at 84% 80%, rgba(14, 165, 233, 0.14), transparent 46%),
    linear-gradient(152deg, #f8fbff 0%, #edf3fe 100%);
}
.login-hero__brand {
  display: flex;
  align-items: center;
  gap: var(--fl-space-md);
  font-weight: 600;
  letter-spacing: 0.5px;
}
.login-logo {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: var(--fl-radius-10);
  background: var(--fl-color-primary);
  color: #fff;
  font-weight: 700;
}
.login-hero__content {
  max-width: 520px;
}
.login-hero__content h1 {
  margin: 0 0 16px;
  font-size: 34px;
  line-height: 1.3;
  color: var(--fl-color-text-primary);
}
.login-hero__content p {
  margin: 0 0 24px;
  color: var(--fl-color-text-secondary);
  line-height: 1.8;
}
.login-hero__content ul {
  margin: 0;
  padding-left: var(--fl-space-20);
  line-height: 2;
  color: #3b4759;
}
.login-hero__content li::marker {
  color: var(--fl-color-primary);
}
.login-hero__footer {
  font-size: 12px;
  color: var(--fl-color-text-tertiary);
}
.login-panel {
  display: grid;
  place-items: center;
  padding: 32px;
  background: transparent;
}
.login-card {
  width: 100%;
  max-width: 420px;
  padding: 32px;
  background: var(--fl-color-surface);
  border: 1px solid var(--fl-color-line-soft);
  border-radius: var(--fl-radius-lg);
  box-shadow: var(--fl-shadow-md);
}
.login-card h2 {
  margin: 0 0 6px;
  font-size: 22px;
}
.login-error {
  margin: 16px 0 8px;
}
.login-submit {
  width: 100%;
  margin-top: 8px;
}
.login-links {
  display: flex;
  justify-content: space-between;
  margin-top: 10px;
}
.enroll-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.enroll-secret {
  padding: 12px 14px;
  border: 1px dashed var(--fl-color-border);
  border-radius: var(--fl-radius-10);
  background: #f8fbff;
}
.enroll-secret__label {
  font-size: 12px;
  color: var(--fl-color-text-secondary);
  margin-bottom: 6px;
}
.enroll-secret__value {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  word-break: break-all;
}
.enroll-secret__value code {
  font-size: 15px;
  letter-spacing: 1px;
  color: var(--fl-color-text-primary);
}
.recovery-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-top: 16px;
}
.recovery-grid code {
  padding: 8px 10px;
  border-radius: 6px;
  background: #f4f7fc;
  text-align: center;
  letter-spacing: 1px;
}
.login-note {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px dashed var(--fl-color-border);
  font-size: 11px;
  color: var(--fl-color-text-secondary);
  word-break: break-all;
}
.login-note strong {
  color: var(--fl-color-text-primary);
  margin-bottom: 2px;
}
@media (max-width: 960px) {
  .login-page {
    grid-template-columns: 1fr;
  }
  .login-hero {
    display: none;
  }
}
</style>
