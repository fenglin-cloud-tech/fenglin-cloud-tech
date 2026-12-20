<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import { buildProvisionRequest, validateProvisionForm, STEP_STATUS_LABELS } from '../suite/provisioning'
import { DOMAIN_LABELS } from '../../../shared/suite-catalog'
import AdminShell from '../components/AdminShell.vue'

const route = useRoute()
const router = useRouter()

const steps = [
  { key: 'suite', label: '选套件' },
  { key: 'units', label: '选单元' },
  { key: 'preset', label: '预置数据' },
  { key: 'confirm', label: '确认开通' },
  { key: 'progress', label: '进度与结果' }
]

const current = ref(0)
const suites = ref([])
const loading = ref(true)
const loadingDetail = ref(false)
const submitting = ref(false)
const error = ref('')
const formErrors = ref([])
const provisioning = ref(null)
const result = ref(null)
const detailCache = reactive({})
const selectedOptional = ref([])
let pollTimer = null

const form = reactive({
  tenantCode: '',
  tenantName: '',
  planCode: 'PRO',
  industryCode: '',
  suiteCodes: [],
  isolationLevel: 0,
  seatQuota: 200,
  trialDays: 14,
  sampleData: false,
  confirmSampleData: false,
  timezone: 'Asia/Shanghai',
  currency: 'CNY',
  locale: 'zh-CN',
  admin: { username: '', displayName: '', mobile: '', email: '' }
})

const selectedSuites = computed(() =>
  suites.value.filter(item => form.suiteCodes.includes(item.suiteCode))
)

const industryOptions = computed(() =>
  [...new Set(selectedSuites.value.map(item => item.industryCode))]
)

const allUnits = computed(() => {
  const map = new Map()
  form.suiteCodes.forEach(suiteCode => {
    const detail = detailCache[suiteCode]
    ;(detail?.units || []).forEach(unit => {
      const existing = map.get(unit.unitCode)
      if (existing) {
        existing.required = existing.required || unit.required
        existing.sources.push(suiteCode)
      } else {
        map.set(unit.unitCode, { ...unit, sources: [suiteCode] })
      }
    })
  })
  return [...map.values()]
})

const requiredUnits = computed(() => allUnits.value.filter(unit => unit.required))
const optionalUnits = computed(() => allUnits.value.filter(unit => !unit.required))
const planUnitCodes = computed(() => [...requiredUnits.value.map(unit => unit.unitCode), ...selectedOptional.value])

const presetPreview = computed(() => {
  const summary = { masterData: 0, sampleDocuments: 0, kpis: 0, roles: 0, featureFlags: 0 }
  form.suiteCodes.forEach(suiteCode => {
    const detail = detailCache[suiteCode]
    if (!detail) {
      return
    }
    summary.masterData += (detail.masterData || []).length
    summary.sampleDocuments += (detail.sampleDocuments || []).length
    summary.kpis += (detail.kpis || []).length
    summary.roles += (detail.roles || []).length
    summary.featureFlags += (detail.featureFlags || []).length
  })
  return summary
})

const provisioningStatus = computed(() => provisioning.value?.status || result.value?.status || '')
const canRetryProvisioning = computed(() => provisioningStatus.value === 'FAILED')
const adminAccount = ref(null)

function toggleSuite(suite) {
  const index = form.suiteCodes.indexOf(suite.suiteCode)
  if (index >= 0) {
    form.suiteCodes.splice(index, 1)
  } else {
    form.suiteCodes.push(suite.suiteCode)
  }
  if (!form.industryCode || !industryOptions.value.includes(form.industryCode)) {
    form.industryCode = industryOptions.value[0] || ''
  }
  selectedOptional.value = []
}

function toggleOptional(unitCode) {
  const index = selectedOptional.value.indexOf(unitCode)
  if (index >= 0) {
    selectedOptional.value.splice(index, 1)
  } else {
    selectedOptional.value.push(unitCode)
  }
}

async function ensureDetails() {
  const missing = form.suiteCodes.filter(code => !detailCache[code])
  if (!missing.length) {
    return
  }
  loadingDetail.value = true
  try {
    const details = await Promise.all(missing.map(code => api.suiteDetail(session.token, code)))
    details.forEach(detail => {
      detailCache[detail.suiteCode] = detail
    })
  } catch (e) {
    error.value = e.message
  } finally {
    loadingDetail.value = false
  }
}

async function next() {
  error.value = ''
  formErrors.value = []
  if (current.value === 0) {
    if (!form.suiteCodes.length) {
      error.value = '请至少选择一个行业套件'
      return
    }
    await ensureDetails()
    current.value = 1
    return
  }
  if (current.value === 1) {
    current.value = 2
    return
  }
  if (current.value === 2) {
    if (form.sampleData && !form.confirmSampleData) {
      error.value = '写入示例数据需要勾选二次确认'
      return
    }
    current.value = 3
    return
  }
  if (current.value === 3) {
    await submit()
  }
}

function prev() {
  error.value = ''
  if (current.value > 0) {
    current.value -= 1
  }
}

async function submit() {
  const errors = validateProvisionForm(form)
  if (errors.length) {
    formErrors.value = errors
    return
  }
  submitting.value = true
  error.value = ''
  adminAccount.value = null
  try {
    result.value = await api.createTenant(session.token, buildProvisionRequest(form))
    current.value = 4
    startPolling()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    submitting.value = false
  }
}

function describeError(e) {
  const hints = {
    FL110601: '套餐未覆盖套件必选单元：请升级套餐，或按加购方式安装',
    FL110207: '租户编码已存在，请更换',
    FL110206: '幂等键冲突：请重新提交开通请求',
    FL110501: '套件不存在或未发布',
    FL110203: '当前状态不允许该操作',
    FL100403: '当前账号无 admin.tenant.write 权限'
  }
  const prefix = e.code ? `[${e.code}] ` : ''
  const hint = hints[e.code] ? `（${hints[e.code]}）` : ''
  return `${prefix}${e.message}${hint}`
}

async function poll() {
  if (!result.value?.tenantId) {
    return
  }
  try {
    provisioning.value = await api.provisioning(session.token, result.value.tenantId)
    if (provisioning.value.status !== 'PROVISIONING') {
      stopPolling()
      loadAdminAccount()
    }
  } catch (e) {
    error.value = describeError(e)
    stopPolling()
  }
}

async function loadAdminAccount() {
  if (!result.value?.tenantId) {
    return
  }
  try {
    adminAccount.value = await api.tenantAdminAccount(session.token, result.value.tenantId)
  } catch {
    adminAccount.value = null
  }
}

async function copyActivationLink() {
  const link = adminAccount.value?.activationLink
  if (!link) {
    return
  }
  try {
    await navigator.clipboard.writeText(link)
  } catch {
    // 非安全上下文下剪贴板不可用，链接仍可在输入框中手工复制
  }
}

function startPolling() {
  stopPolling()
  poll()
  pollTimer = setInterval(poll, 1200)
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

async function retryProvisioning() {
  if (!result.value?.tenantId) {
    return
  }
  error.value = ''
  try {
    provisioning.value = await api.retryProvisioning(session.token, result.value.tenantId)
    startPolling()
  } catch (e) {
    error.value = describeError(e)
  }
}

function goTenantSuites() {
  router.push({ name: 'tenant-suites', query: { tenant: result.value?.tenantId || '' } })
}

async function loadSuites() {
  loading.value = true
  error.value = ''
  try {
    const page = await api.suites(session.token, { status: 'PUBLISHED', size: 100 })
    suites.value = page.items || []
    const preset = String(route.query.suite || '')
    if (preset && suites.value.some(item => item.suiteCode === preset)) {
      form.suiteCodes = [preset]
      const suite = suites.value.find(item => item.suiteCode === preset)
      form.industryCode = suite?.industryCode || ''
    }
  } catch (e) {
    error.value = describeError(e)
  } finally {
    loading.value = false
  }
}

onMounted(loadSuites)
onBeforeUnmount(stopPolling)
</script>

<template>
  <AdminShell
    title="租户开通向导"
    subtitle="选套件 → 选单元 → 预置数据 → 确认 → 进度与结果；开通为异步编排，页面按 GET /api/admin/tenants/{tenantId}/provisioning 轮询步骤"
  >
    <template #actions>
      <button class="btn" type="button" @click="router.push({ name: 'tenant-suites' })">租户套件管理</button>
    </template>

    <ol class="wizard-steps">
      <li
        v-for="(step, index) in steps"
        :key="step.key"
        :class="{ active: current === index, done: current > index }"
      >
        <span class="wizard-index">{{ index + 1 }}</span>
        <span>{{ step.label }}</span>
      </li>
    </ol>

    <div v-if="error" class="notice-box">{{ error }}</div>
    <div v-if="formErrors.length" class="notice-box">
      <ul style="margin: 0; padding-left: 18px;">
        <li v-for="item in formErrors" :key="item">{{ item }}</li>
      </ul>
    </div>

    <!-- 1 选套件 -->
    <section v-if="current === 0" class="card">
      <div class="section-head-row">
        <h2 style="font-size: 16px;">选择行业套件</h2>
        <span class="muted" style="font-size: 12px;">支持多选；必选单元由套件版本固化，不可取消</span>
      </div>
      <div v-if="loading" class="muted">正在加载套件目录…</div>
      <div v-else class="suite-pick-grid">
        <button
          v-for="suite in suites"
          :key="suite.suiteCode"
          type="button"
          class="suite-pick"
          :class="{ selected: form.suiteCodes.includes(suite.suiteCode) }"
          @click="toggleSuite(suite)"
        >
          <div class="suite-item-head">
            <strong>{{ suite.suiteName }}</strong>
            <span class="pill">v{{ suite.latestVersion }}</span>
          </div>
          <div class="muted suite-item-meta">{{ suite.suiteCode }} · {{ suite.industryCode }}</div>
          <div class="muted suite-item-desc">{{ suite.description }}</div>
        </button>
      </div>
    </section>

    <!-- 2 选单元 -->
    <section v-if="current === 1" class="card">
      <div class="section-head-row">
        <h2 style="font-size: 16px;">确认开通单元</h2>
        <span class="muted" style="font-size: 12px;">
          必选 {{ requiredUnits.length }} 个 · 可选 {{ optionalUnits.length }} 个 · 计划启用 {{ planUnitCodes.length }} 个
        </span>
      </div>
      <p class="muted hint">
        单元是安装/卸载/权益的最小粒度（设计文档 01 §1）。必选单元跟随套件，不可取消；可选单元默认不启用，
        勾选后进入开通计划，开通完成后在「租户套件管理」按加购流程启用。
        04 §2.1.1 的开通请求未定义单元选择字段，因此本步骤仅形成开通计划，不改变请求体字段。
      </p>
      <div v-if="loadingDetail" class="muted">正在加载套件清单…</div>
      <table v-else>
        <thead>
          <tr><th>单元</th><th>业务域</th><th>应用入口</th><th>来源套件</th><th>开启</th></tr>
        </thead>
        <tbody>
          <tr v-for="unit in allUnits" :key="unit.unitCode">
            <td>
              <strong>{{ unit.unitCode }}</strong>
              <span class="muted"> {{ unit.name }}</span>
            </td>
            <td>{{ DOMAIN_LABELS[unit.domain] || unit.domain || '—' }}</td>
            <td class="mono muted">{{ (unit.appIds || []).join('、') }}</td>
            <td class="muted" style="font-size: 12px;">{{ unit.sources.join('、') }}</td>
            <td>
              <span v-if="unit.required" class="pill">必选</span>
              <label v-else class="check-inline">
                <input
                  type="checkbox"
                  :checked="selectedOptional.includes(unit.unitCode)"
                  @change="toggleOptional(unit.unitCode)"
                />
                可选
              </label>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <!-- 3 预置数据 -->
    <section v-if="current === 2" class="card">
      <div class="section-head-row">
        <h2 style="font-size: 16px;">预置数据与开通参数</h2>
        <span class="muted" style="font-size: 12px;">示例单据统一 DRAFT，不触发审批与凭证</span>
      </div>
      <div class="preset-grid">
        <div class="preset-cell">
          <strong>{{ presetPreview.masterData }}</strong>
          <span class="muted">预置主数据</span>
        </div>
        <div class="preset-cell">
          <strong>{{ presetPreview.kpis }}</strong>
          <span class="muted">KPI 模板</span>
        </div>
        <div class="preset-cell">
          <strong>{{ presetPreview.sampleDocuments }}</strong>
          <span class="muted">示例单据</span>
        </div>
        <div class="preset-cell">
          <strong>{{ presetPreview.roles }}</strong>
          <span class="muted">角色模板</span>
        </div>
        <div class="preset-cell">
          <strong>{{ presetPreview.featureFlags }}</strong>
          <span class="muted">功能开关</span>
        </div>
      </div>

      <label class="check-line">
        <input v-model="form.sampleData" type="checkbox" />
        预置示例数据（sampleData）
      </label>
      <label class="check-line" :class="{ disabled: !form.sampleData }">
        <input v-model="form.confirmSampleData" type="checkbox" :disabled="!form.sampleData" />
        二次确认：示例数据仅用于演示，不含真实姓名/手机号/银行账号（confirmSampleData）
      </label>

      <div class="form-grid">
        <div class="field">
          <label>时区（options.timezone）</label>
          <input v-model="form.timezone" />
        </div>
        <div class="field">
          <label>币种（options.currency）</label>
          <input v-model="form.currency" maxlength="3" />
        </div>
        <div class="field">
          <label>语言（options.locale）</label>
          <input v-model="form.locale" />
        </div>
        <div class="field">
          <label>隔离等级（isolationLevel）</label>
          <select v-model.number="form.isolationLevel">
            <option :value="0">L0 共享库</option>
            <option :value="1">L1 独立 Schema</option>
            <option :value="2">L2 独立实例</option>
            <option :value="3">L3 私有化</option>
          </select>
        </div>
      </div>
    </section>

    <!-- 4 确认 -->
    <section v-if="current === 3" class="card">
      <div class="section-head-row">
        <h2 style="font-size: 16px;">企业信息与管理员</h2>
        <span class="muted" style="font-size: 12px;">开通后由 IAM 创建租户管理员并下发激活令牌</span>
      </div>
      <div class="form-grid">
        <div class="field">
          <label>租户编码（tenantCode，4-32 位小写）</label>
          <input v-model="form.tenantCode" placeholder="acme" />
        </div>
        <div class="field">
          <label>企业名称（tenantName）</label>
          <input v-model="form.tenantName" placeholder="ACME 精密制造有限公司" />
        </div>
        <div class="field">
          <label>套餐（planCode）</label>
          <select v-model="form.planCode">
            <option value="BASIC">BASIC</option>
            <option value="PRO">PRO</option>
            <option value="ULTIMATE">ULTIMATE</option>
          </select>
        </div>
        <div class="field">
          <label>行业编码（industryCode）</label>
          <select v-model="form.industryCode">
            <option v-for="code in industryOptions" :key="code" :value="code">{{ code }}</option>
          </select>
        </div>
        <div class="field">
          <label>席位数（seatQuota）</label>
          <input v-model="form.seatQuota" inputmode="numeric" />
        </div>
        <div class="field">
          <label>试用天数（trialDays，0-30）</label>
          <input v-model="form.trialDays" inputmode="numeric" />
        </div>
        <div class="field">
          <label>管理员登录名（admin.username）</label>
          <input v-model="form.admin.username" placeholder="acme_admin" />
        </div>
        <div class="field">
          <label>管理员姓名（admin.displayName）</label>
          <input v-model="form.admin.displayName" />
        </div>
        <div class="field">
          <label>管理员手机（admin.mobile，E.164）</label>
          <input v-model="form.admin.mobile" placeholder="+8613800138000" />
        </div>
        <div class="field">
          <label>管理员邮箱（admin.email）</label>
          <input v-model="form.admin.email" placeholder="admin@acme.example" />
        </div>
      </div>

      <h3 class="section-title">开通摘要</h3>
      <table>
        <tbody>
          <tr><th style="width: 180px;">套件</th><td>{{ form.suiteCodes.join('、') || '—' }}</td></tr>
          <tr><th>行业编码</th><td>{{ form.industryCode || '—' }}</td></tr>
          <tr><th>单元</th><td>必选 {{ requiredUnits.length }} 个，可选计划启用 {{ selectedOptional.length }} 个</td></tr>
          <tr><th>预置数据</th><td>{{ form.sampleData ? '写入示例数据（已二次确认）' : '不写入示例数据' }}</td></tr>
          <tr><th>套餐 / 席位 / 试用</th><td>{{ form.planCode }} · {{ form.seatQuota || '套餐默认' }} 席位 · {{ form.trialDays || 0 }} 天</td></tr>
          <tr><th>区域设置</th><td>{{ form.timezone }} · {{ form.currency }} · {{ form.locale }}</td></tr>
        </tbody>
      </table>
      <p class="muted hint">
        提交调用 POST /api/admin/tenants（需 Idempotency-Key），返回 202 与 provisioningId；
        幂等键相同且请求一致时返回同一开通实例。
      </p>
    </section>

    <!-- 5 进度与结果 -->
    <section v-if="current === 4" class="card">
      <div class="section-head-row">
        <h2 style="font-size: 16px;">开通进度</h2>
        <span
          class="pill"
          :class="{ gray: provisioningStatus === 'PROVISIONING', red: provisioningStatus === 'PROVISION_FAILED' }"
        >
          {{ provisioningStatus || 'PROVISIONING' }}
        </span>
      </div>
      <p class="muted hint">
        租户 {{ result?.tenantId }} · 开通实例 {{ result?.provisioningId }} · 预计 {{ result?.estimatedSteps }} 个步骤。
        步骤按设计文档 01 §7.2 顺序执行：先订阅、再权益、再套件。
      </p>

      <div v-if="provisioning?.lastError" class="notice-box">{{ provisioning.lastError }}</div>

      <div v-if="adminAccount" class="card" style="background: #f7fbfd; margin-bottom: 12px;">
        <div class="section-head-row">
          <h3 style="font-size: 14px;">租户管理员账号与激活链接</h3>
          <span class="pill" :class="{ gray: adminAccount.status !== 'ACTIVE' }">{{ adminAccount.status }}</span>
        </div>
        <p class="muted" style="font-size: 12px; margin: 8px 0;">
          账号 {{ adminAccount.username }}（{{ adminAccount.employeeId }}）。
          激活链接含一次性令牌，仅本次可读取，请通过可信渠道交付租户管理员，24 小时内完成首次口令设置。
        </p>
        <div class="field" style="margin: 0;">
          <label>激活链接</label>
          <input :value="adminAccount.activationLink || '—'" readonly data-testid="activation-link" />
        </div>
        <p class="muted" style="font-size: 12px; margin-top: 8px;">
          有效期至 {{ adminAccount.activationExpiresAt?.replace('T', ' ').slice(0, 19) || '—' }}
        </p>
        <button class="btn small" type="button" :disabled="!adminAccount.activationLink" @click="copyActivationLink">
          复制链接
        </button>
      </div>

      <table>
        <thead><tr><th>步骤</th><th>状态</th><th>尝试</th><th>开始</th><th>结束</th><th>错误</th></tr></thead>
        <tbody>
          <tr v-for="step in provisioning?.steps || []" :key="step.stepCode">
            <td class="mono">{{ step.stepCode }}</td>
            <td>
              <span
                class="pill"
                :class="{ gray: step.status === 'PENDING', red: step.status === 'FAILED' }"
              >{{ STEP_STATUS_LABELS[step.status] || step.status }}</span>
            </td>
            <td>{{ step.attempts }}</td>
            <td class="muted" style="font-size: 12px;">{{ step.startedAt?.replace('T', ' ').slice(0, 19) || '—' }}</td>
            <td class="muted" style="font-size: 12px;">{{ step.finishedAt?.replace('T', ' ').slice(0, 19) || '—' }}</td>
            <td class="muted" style="font-size: 12px;">{{ step.error || '—' }}</td>
          </tr>
          <tr v-if="!(provisioning?.steps || []).length">
            <td colspan="6" class="muted">正在创建开通实例…</td>
          </tr>
        </tbody>
      </table>

      <div class="wizard-actions">
        <button v-if="canRetryProvisioning" class="btn primary" type="button" @click="retryProvisioning">
          重试失败步骤
        </button>
        <button v-if="provisioningStatus === 'SUCCEEDED'" class="btn primary" type="button" @click="goTenantSuites">
          查看租户套件
        </button>
        <button class="btn" type="button" @click="router.push({ name: 'suite-catalog' })">返回套件目录</button>
      </div>
    </section>

    <div v-if="current < 4" class="wizard-actions">
      <button v-if="current > 0" class="btn" type="button" @click="prev">上一步</button>
      <button class="btn primary" type="button" :disabled="submitting" @click="next">
        {{ submitting ? '提交中…' : current === 3 ? '提交开通' : '下一步' }}
      </button>
    </div>
  </AdminShell>
</template>
