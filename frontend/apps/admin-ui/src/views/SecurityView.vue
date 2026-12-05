<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Key, Lock, RefreshRight } from '@element-plus/icons-vue'
import { PageHeader } from '@fenglin/ui-admin'
import { authApi, type MfaEnrollmentView, type MfaStatusView } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const status = ref<MfaStatusView | null>(null)
const error = ref('')

const enrollment = ref<MfaEnrollmentView | null>(null)
const enrollCode = ref('')
const enrollLoading = ref(false)

const actionDialog = ref<'disable' | 'regenerate' | ''>('')
const actionCode = ref('')
const actionMethod = ref<'TOTP' | 'RECOVERY_CODE'>('TOTP')
const actionLoading = ref(false)
const actionError = ref('')

const recoveryDialog = ref(false)
const recoveryCodes = ref<string[]>([])
const recoveryReason = ref('')

const actionTitle = ref('')

onMounted(loadStatus)

async function loadStatus() {
  loading.value = true
  error.value = ''
  try {
    status.value = await authApi.mfaStatus()
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

async function startEnroll() {
  loading.value = true
  error.value = ''
  try {
    enrollment.value = await authApi.mfaEnroll()
    enrollCode.value = ''
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

async function confirmEnroll() {
  if (!/^\d{6}$/.test(enrollCode.value)) {
    ElMessage.warning('请输入认证器中的 6 位动态码')
    return
  }
  enrollLoading.value = true
  try {
    const result = await authApi.mfaConfirm(enrollCode.value)
    enrollment.value = null
    showRecoveryCodes(result.recovery_codes, '绑定成功，请立即保存恢复码')
    await loadStatus()
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    enrollLoading.value = false
  }
}

function openAction(kind: 'disable' | 'regenerate') {
  actionDialog.value = kind
  actionTitle.value = kind === 'disable' ? '关闭 MFA' : '重新生成恢复码'
  actionCode.value = ''
  actionMethod.value = 'TOTP'
  actionError.value = ''
}

async function submitAction() {
  if (!actionCode.value.trim()) {
    actionError.value = actionMethod.value === 'TOTP' ? '请输入 6 位动态码' : '请输入恢复码'
    return
  }
  actionLoading.value = true
  actionError.value = ''
  try {
    if (actionDialog.value === 'disable') {
      await authApi.mfaDisable(actionCode.value.trim(), actionMethod.value)
      ElMessage.success('MFA 已关闭，所有会话已失效，请重新登录')
      actionDialog.value = ''
      auth.reset()
      await router.replace({ name: 'login' })
      return
    }
    const result = await authApi.mfaRegenerateRecoveryCodes(actionCode.value.trim(), actionMethod.value)
    actionDialog.value = ''
    showRecoveryCodes(result.recovery_codes, '旧恢复码已全部作废，请保存新恢复码')
    await loadStatus()
  } catch (err) {
    actionError.value = describeError(err)
  } finally {
    actionLoading.value = false
  }
}

function showRecoveryCodes(codes: string[], reason: string) {
  recoveryCodes.value = codes
  recoveryReason.value = reason
  recoveryDialog.value = true
}

async function copySecret() {
  if (!enrollment.value) return
  try {
    await navigator.clipboard.writeText(enrollment.value.secret)
    ElMessage.success('密钥已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择文本复制')
  }
}

async function copyRecoveryCodes() {
  try {
    await navigator.clipboard.writeText(recoveryCodes.value.join('\n'))
    ElMessage.success('恢复码已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择文本复制')
  }
}
</script>

<template>
  <div class="security-page">
    <PageHeader
      module="账号安全"
      title="账号安全"
      description="管理当前账号的动态口令（MFA）与一次性恢复码。恢复码只在天生/重置时显示一次。"
    />

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" class="security-alert" />

    <el-card v-loading="loading" class="security-card">
      <div class="security-row">
        <div class="security-row__icon"><Lock /></div>
        <div class="security-row__body">
          <div class="security-row__title">
            动态口令（TOTP）
            <el-tag :type="status?.enabled ? 'success' : 'info'" size="small">
              {{ status?.enabled ? '已启用' : '未启用' }}
            </el-tag>
          </div>
          <div class="security-row__desc">
            使用飞书、Google Authenticator、1Password 等认证器生成 6 位动态码。
          </div>
          <div v-if="status?.enabled" class="security-row__meta">
            剩余恢复码：{{ status.recovery_codes_remaining }} 个
            <span v-if="status.confirmed_at"> · 启用时间：{{ status.confirmed_at }}</span>
          </div>
        </div>
        <div class="security-row__actions">
          <el-button v-if="!status?.enabled" type="primary" :icon="Key" @click="startEnroll">
            绑定 MFA
          </el-button>
          <template v-else>
            <el-button :icon="RefreshRight" @click="openAction('regenerate')">重新生成恢复码</el-button>
            <el-button type="danger" plain @click="openAction('disable')">关闭 MFA</el-button>
          </template>
        </div>
      </div>
    </el-card>

    <el-card v-if="enrollment" class="security-card" header="绑定动态口令">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="密钥只显示一次"
        description="请在认证器中手动添加以下密钥，或直接粘贴 otpauth 链接；确认绑定前不要关闭页面。"
      />
      <div class="secret-box">
        <div class="secret-box__label">手动录入密钥</div>
        <div class="secret-box__value">
          <code>{{ enrollment.secret }}</code>
          <el-button link type="primary" @click="copySecret">复制</el-button>
        </div>
        <div class="secret-box__uri">{{ enrollment.otpauth_uri }}</div>
      </div>
      <el-form label-position="top" @submit.prevent="confirmEnroll">
        <el-form-item label="认证器当前 6 位动态码">
          <el-input
            v-model="enrollCode"
            maxlength="6"
            placeholder="000000"
            :prefix-icon="Key"
            autofocus
            @keyup.enter="confirmEnroll"
          />
        </el-form-item>
        <el-button type="primary" :loading="enrollLoading" @click="confirmEnroll">确认绑定</el-button>
        <el-button @click="enrollment = null">取消</el-button>
      </el-form>
    </el-card>

    <el-dialog
      :model-value="actionDialog !== ''"
      @update:model-value="(open: boolean) => { if (!open) actionDialog = '' }"
      :title="actionTitle"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        :title="actionDialog === 'disable' ? '关闭后所有会话将立即失效' : '旧恢复码将全部作废'"
      />
      <el-form label-position="top" class="action-form" @submit.prevent="submitAction">
        <el-form-item :label="actionMethod === 'TOTP' ? '当前 6 位动态码' : '一次性恢复码'">
          <el-input
            v-model="actionCode"
            :maxlength="actionMethod === 'TOTP' ? 6 : 9"
            :placeholder="actionMethod === 'TOTP' ? '000000' : 'ABCD-EFGH'"
            :prefix-icon="Key"
            @keyup.enter="submitAction"
          />
        </el-form-item>
        <el-button link type="primary" @click="actionMethod = actionMethod === 'TOTP' ? 'RECOVERY_CODE' : 'TOTP'">
          {{ actionMethod === 'TOTP' ? '改用恢复码' : '改用动态码' }}
        </el-button>
        <el-alert v-if="actionError" type="error" :closable="false" show-icon :title="actionError" />
      </el-form>
      <template #footer>
        <el-button @click="actionDialog = ''">取消</el-button>
        <el-button type="primary" :loading="actionLoading" @click="submitAction">确认</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="recoveryDialog" title="一次性恢复码" width="560px" :close-on-click-modal="false"
      :show-close="false">
      <el-alert type="warning" :closable="false" show-icon title="只显示一次" :description="recoveryReason" />
      <div class="recovery-grid">
        <code v-for="item in recoveryCodes" :key="item">{{ item }}</code>
      </div>
      <template #footer>
        <el-button @click="copyRecoveryCodes">复制全部</el-button>
        <el-button type="primary" @click="recoveryDialog = false">我已保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.security-page {
  padding: 0 4px 24px;
}
.security-alert {
  margin-bottom: 12px;
}
.security-card {
  margin-bottom: 16px;
}
.security-row {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}
.security-row__icon {
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 10px;
  background: #eef4ff;
  color: var(--fl-color-primary);
}
.security-row__body {
  flex: 1;
  min-width: 0;
}
.security-row__title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}
.security-row__desc {
  margin-top: 6px;
  color: var(--fl-color-text-secondary);
  line-height: 1.7;
}
.security-row__meta {
  margin-top: 6px;
  font-size: 12px;
  color: var(--fl-color-text-tertiary);
}
.security-row__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}
.secret-box {
  margin: 16px 0;
  padding: 12px 14px;
  border: 1px dashed var(--fl-color-border);
  border-radius: 10px;
  background: #f8fbff;
}
.secret-box__label {
  font-size: 12px;
  color: var(--fl-color-text-secondary);
}
.secret-box__value {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 6px;
}
.secret-box__value code {
  font-size: 15px;
  letter-spacing: 1px;
  word-break: break-all;
}
.secret-box__uri {
  margin-top: 8px;
  font-size: 11px;
  color: var(--fl-color-text-tertiary);
  word-break: break-all;
}
.action-form {
  margin-top: 12px;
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
</style>
