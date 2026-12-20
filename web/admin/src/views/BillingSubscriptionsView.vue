<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import StatusPill from '../components/StatusPill.vue'
import TenantBar from '../components/TenantBar.vue'
import { useTenantSelection } from '../billing/useTenantSelection'
import { BILLING_CYCLE_LABELS, EDITION_LABELS, EFFECTIVE_MODES } from '../billing/labels'
import { formatDate, formatDateTime, daysUntil } from '../billing/format'
import {
  SUBSCRIPTION_FLOW,
  resolveChangeMode,
  subscriptionActions
} from '../billing/subscriptionFlow'

const { tenantId, loading: tenantLoading, loadTenants } = useTenantSelection()

const plans = ref([])
const subscription = ref(null)
const planDetail = ref(null)
const loading = ref(false)
const notFound = ref(false)
const error = ref('')
const notice = ref('')
const saving = ref(false)
const activeAction = ref('')

const createForm = reactive({
  planCode: '',
  planVersion: '',
  trialDays: 14,
  seats: 50,
  billingCycle: '',
  autoRenew: true,
  source: 'ADMIN',
  suites: ''
})

const actionForm = reactive({
  targetPlanCode: '',
  targetPlanVersion: '',
  effectiveMode: 'IMMEDIATE',
  seats: null,
  reason: '',
  itemCode: '',
  quantity: 1,
  itemAction: 'ADD'
})

const actions = computed(() => subscriptionActions(subscription.value?.status))
const currentPlan = computed(() => plans.value.find(plan => plan.planCode === subscription.value?.planCode))
const activeVersion = computed(() => {
  if (!planDetail.value || !subscription.value) {
    return null
  }
  // 后端详情契约（04 §2.2.1）：单个 version，units 平级返回；兼容 versions 数组。
  const versions = planDetail.value.versions
    || (planDetail.value.version ? [planDetail.value.version] : [])
  const found = versions.find(version => version.version === subscription.value.planVersion) || null
  return found
    ? { ...found, units: found.units || planDetail.value.units || [] }
    : null
})
const addonUnits = computed(() =>
  (activeVersion.value?.units || []).filter(unit => !unit.included && Number(unit.addonPrice) > 0)
)
const targetPlan = computed(() => plans.value.find(plan => plan.planCode === actionForm.targetPlanCode))
const willDowngrade = computed(() => {
  const from = currentPlan.value?.edition
  const to = targetPlan.value?.edition
  if (!from || !to) {
    return false
  }
  return resolveChangeMode({ fromEdition: from, toEdition: to }).downgraded
})
const flowIndex = computed(() =>
  SUBSCRIPTION_FLOW.findIndex(item => item.status === subscription.value?.status)
)

function normalizeError(e) {
  const details = e.details ? `（${JSON.stringify(e.details)}）` : ''
  return `${e.code ? `[${e.code}] ` : ''}${e.message}${details}`
}

function resetActionForm() {
  actionForm.targetPlanCode = subscription.value?.planCode || ''
  actionForm.targetPlanVersion = subscription.value?.planVersion || ''
  actionForm.effectiveMode = 'IMMEDIATE'
  actionForm.seats = subscription.value?.seats || null
  actionForm.reason = ''
  actionForm.itemCode = ''
  actionForm.quantity = 1
  actionForm.itemAction = 'ADD'
}

function openAction(action) {
  activeAction.value = action
  error.value = ''
  notice.value = ''
  resetActionForm()
}

async function loadPlans() {
  try {
    const data = await api.billingPlans(session.token, { size: 100 })
    plans.value = data?.items || data || []
    if (!createForm.planCode && plans.value.length) {
      createForm.planCode = plans.value.find(plan => plan.edition === 'PRO')?.planCode || plans.value[0].planCode
    }
  } catch (e) {
    error.value = normalizeError(e)
  }
}

async function loadSubscription() {
  if (!tenantId.value) {
    return
  }
  loading.value = true
  error.value = ''
  notice.value = ''
  subscription.value = null
  notFound.value = false
  activeAction.value = ''
  try {
    subscription.value = await api.billingSubscription(session.token, tenantId.value)
  } catch (e) {
    if (e.status === 404 || e.code === 'FL120501') {
      notFound.value = true
    } else {
      error.value = normalizeError(e)
    }
    loading.value = false
    return
  }
  try {
    planDetail.value = await api.billingPlan(session.token, subscription.value.planCode)
  } catch (e) {
    planDetail.value = null
    error.value = normalizeError(e)
  }
  resetActionForm()
  loading.value = false
}

async function refreshAll() {
  await loadTenants()
  await loadSubscription()
}

async function createSubscription() {
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const body = {
      tenantId: tenantId.value,
      planCode: createForm.planCode,
      seats: Number(createForm.seats),
      trialDays: Number(createForm.trialDays),
      autoRenew: Boolean(createForm.autoRenew),
      source: createForm.source
    }
    if (createForm.planVersion !== '' && createForm.planVersion !== null) {
      body.planVersion = Number(createForm.planVersion)
    }
    if (createForm.billingCycle) {
      body.billingCycle = createForm.billingCycle
    }
    const suites = createForm.suites
      .split(',')
      .map(item => item.trim())
      .filter(Boolean)
    if (suites.length) {
      body.suites = suites
    }
    const created = await api.createBillingSubscription(session.token, body)
    notice.value = `订阅 ${created.subscriptionId} 已创建，状态 ${created.status}`
    await loadSubscription()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function submitAction() {
  if (!subscription.value) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  const id = subscription.value.subscriptionId
  try {
    if (activeAction.value === 'activate') {
      await api.activateBillingSubscription(session.token, id)
      notice.value = '试用已转正，首期账单按设计生成（可在账单与收款中查看）'
    } else if (activeAction.value === 'change') {
      const mode = willDowngrade.value ? 'NEXT_PERIOD' : actionForm.effectiveMode
      await api.changeBillingSubscription(session.token, id, {
        targetPlanCode: actionForm.targetPlanCode,
        targetPlanVersion: Number(actionForm.targetPlanVersion) || undefined,
        effectiveMode: mode,
        seats: actionForm.seats === null || actionForm.seats === '' ? undefined : Number(actionForm.seats),
        reason: actionForm.reason || undefined
      })
      notice.value = willDowngrade.value
        ? '降级已登记为下期生效，当期权益保留'
        : '套餐变更已生效，权益将在事件消费后重算'
    } else if (activeAction.value === 'seats') {
      await api.changeBillingSubscriptionSeats(session.token, id, {
        seats: Number(actionForm.seats),
        effectiveMode: actionForm.effectiveMode,
        reason: actionForm.reason || undefined
      })
      notice.value = '席位已调整；本期按整期计费，比例折算本期留桩'
    } else if (activeAction.value === 'items') {
      await api.changeBillingSubscriptionItems(session.token, id, {
        itemType: 'UNIT',
        itemCode: actionForm.itemCode,
        quantity: Number(actionForm.quantity),
        action: actionForm.itemAction,
        effectiveMode: actionForm.effectiveMode
      })
      notice.value = actionForm.itemAction === 'ADD'
        ? '单元已加购并立即生效'
        : '单元移除已登记，下期生效，当期仍保留权益'
    } else if (activeAction.value === 'renew') {
      await api.renewBillingSubscription(session.token, id)
      notice.value = '续费成功，已进入新账期并生成账单'
    } else if (activeAction.value === 'suspend') {
      await api.suspendBillingSubscription(session.token, id, actionForm.reason)
      notice.value = '订阅已停用，租户将进入只读状态'
    } else if (activeAction.value === 'resume') {
      await api.resumeBillingSubscription(session.token, id)
      notice.value = '订阅已恢复为 ACTIVE'
    } else if (activeAction.value === 'cancel') {
      await api.cancelBillingSubscription(session.token, id)
      notice.value = '已登记取消，服务保留至当前账期结束'
    }
    activeAction.value = ''
    await loadSubscription()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

watch(
  tenantId,
  value => {
    if (value) {
      loadSubscription()
    }
  },
  { immediate: true }
)

watch(
  () => createForm.planCode,
  code => {
    const plan = plans.value.find(item => item.planCode === code)
    createForm.planVersion = plan?.latestVersion || ''
  }
)

loadPlans()
</script>

<template>
  <AdminShell
    active="subscriptions"
    title="订阅管理"
    subtitle="试用、开通、变更、续费、停用、恢复与取消；状态机与动作校验对齐设计文档 02 §4。接口前缀 /api/admin/billing/subscriptions。"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="refreshAll">
        {{ loading ? '加载中…' : '刷新订阅' }}
      </button>
    </template>

    <TenantBar
      v-model="tenantId"
      :loading="tenantLoading || loading"
      @refresh="refreshAll"
    />

    <div v-if="error" class="alert danger">
      <span>{{ error }}</span>
      <button class="btn small" type="button" @click="error = ''">关闭</button>
    </div>
    <div v-if="notice" class="alert ok">{{ notice }}</div>

    <section v-if="loading" class="card muted">正在加载订阅…</section>

    <template v-else-if="subscription">
      <div class="billing-banner" :data-status="subscription.status">
        <strong>{{ subscription.status }}</strong>
        <span v-if="subscription.status === 'TRIAL'">
          试用剩余 {{ daysUntil(subscription.trialEndAt) ?? 0 }} 天（到期 {{ formatDate(subscription.trialEndAt) }}），试用期不生成账单。
        </span>
        <span v-else-if="subscription.status === 'PAST_DUE'">
          续费失败进入 7 天宽限期，请尽快登记收款；逾期将转 SUSPENDED。
        </span>
        <span v-else-if="subscription.status === 'SUSPENDED'">
          已停用：业务只读、仅管理员可登录；30 天后转 EXPIRED。
        </span>
        <span v-else-if="subscription.status === 'CANCELLED'">
          已登记取消，服务保留至 {{ formatDate(subscription.currentPeriodEnd) }}，到期转 EXPIRED。
        </span>
        <span v-else-if="subscription.status === 'EXPIRED'">
          订阅已过期，数据保留 90 天。
        </span>
        <span v-else>
          订阅正常，当前账期至 {{ formatDate(subscription.currentPeriodEnd) }}。
        </span>
      </div>

      <div class="two-col">
        <section class="card">
          <div class="section-head-row">
            <h2>订阅概览</h2>
            <StatusPill :status="subscription.status" />
          </div>
          <dl class="kv">
            <div><dt>订阅 ID</dt><dd class="mono">{{ subscription.subscriptionId }}</dd></div>
            <div><dt>租户</dt><dd>{{ tenantId }}</dd></div>
            <div><dt>套餐</dt><dd>{{ currentPlan?.planName || subscription.planCode }} · v{{ subscription.planVersion }}</dd></div>
            <div><dt>版本类型</dt><dd>{{ EDITION_LABELS[currentPlan?.edition] || currentPlan?.edition || '—' }}</dd></div>
            <div><dt>计费周期</dt><dd>{{ BILLING_CYCLE_LABELS[subscription.billingCycle] || subscription.billingCycle }}</dd></div>
            <div><dt>购买席位</dt><dd>{{ subscription.seats }}</dd></div>
            <div><dt>开始时间</dt><dd>{{ formatDateTime(subscription.startAt) }}</dd></div>
            <div><dt>当前账期</dt><dd>{{ formatDate(subscription.currentPeriodStart) }} 至 {{ formatDate(subscription.currentPeriodEnd) }}</dd></div>
            <div><dt>试用到期</dt><dd>{{ subscription.trialEndAt ? formatDateTime(subscription.trialEndAt) : '—' }}</dd></div>
            <div><dt>自动续费</dt><dd>{{ subscription.autoRenew ? '开启' : '关闭' }}</dd></div>
            <div><dt>期末取消</dt><dd>{{ subscription.cancelAtPeriodEnd ? '是' : '否' }}</dd></div>
            <div><dt>来源 / 修订</dt><dd>{{ subscription.source }} · rev {{ subscription.revision }}</dd></div>
          </dl>
        </section>

        <section class="card">
          <div class="section-head-row">
            <h2>套餐限额与单元</h2>
            <span class="pill">{{ subscription.units?.length || 0 }} 个单元</span>
          </div>
          <div v-if="activeVersion" class="quota-strip">
            <span>席位区间 <b>{{ activeVersion.minSeats }}–{{ activeVersion.maxSeats ?? '不限' }}</b></span>
            <span>席位配额 <b>{{ activeVersion.quota?.seat ?? '不限' }}</b></span>
            <span>API QPS <b>{{ activeVersion.quota?.apiQps ?? '—' }}</b></span>
            <span>存储 <b>{{ activeVersion.quota?.storageGb ?? '—' }} GB</b></span>
          </div>
          <p v-else class="muted">套餐版本快照未加载</p>
          <div class="unit-chips" style="margin-top: 14px;">
            <span v-for="unit in subscription.units || []" :key="unit" class="unit-chip">{{ unit }}</span>
          </div>
          <p class="muted" style="font-size: 12px; margin-top: 10px;">
            席位口径：ACTIVE 账号且存在租户 membership；平台三员与服务账号不计入；同一用户多租户各占 1 席。
          </p>
        </section>
      </div>

      <section class="card">
        <div class="section-head-row">
          <h2>状态流转</h2>
          <span class="muted">当前：{{ subscription.status }}</span>
        </div>
        <ol class="flow">
          <li
            v-for="(state, index) in SUBSCRIPTION_FLOW"
            :key="state.status"
            :class="{ current: state.status === subscription.status, passed: flowIndex > index }"
          >
            <div class="flow-dot">{{ index + 1 }}</div>
            <div>
              <strong>{{ state.label }}</strong>
              <p class="muted">{{ state.summary }}</p>
              <p class="flow-access">{{ state.access }}</p>
            </div>
          </li>
        </ol>
        <p class="muted" style="font-size: 12px; margin-top: 12px;">
          流转规则：试用到期/转正 → ACTIVE；续费失败 → PAST_DUE（7 天宽限）→ SUSPENDED（30 天）→ EXPIRED；
          取消在期末生效；期末取消/到期 → EXPIRED。
        </p>
      </section>

      <section class="card">
        <div class="section-head-row">
          <h2>生命周期操作</h2>
          <span class="muted">按钮按当前状态启用，服务端仍做二次校验</span>
        </div>
        <div class="action-bar">
          <button v-if="actions.activate" class="btn primary" type="button" @click="openAction('activate')">试用转正</button>
          <button v-if="actions.change" class="btn" type="button" @click="openAction('change')">套餐变更</button>
          <button v-if="actions.seats" class="btn" type="button" @click="openAction('seats')">调整席位</button>
          <button v-if="actions.addItem || actions.removeItem" class="btn" type="button" @click="openAction('items')">加购 / 移除单元</button>
          <button v-if="actions.renew" class="btn" type="button" @click="openAction('renew')">手工续费</button>
          <button v-if="actions.suspend" class="btn danger" type="button" @click="openAction('suspend')">停用订阅</button>
          <button v-if="actions.resume" class="btn primary" type="button" @click="openAction('resume')">恢复订阅</button>
          <button v-if="actions.cancel" class="btn" type="button" @click="openAction('cancel')">取消（期末）</button>
          <span v-if="!Object.values(actions).some(Boolean)" class="muted">当前状态无可用操作</span>
        </div>

        <form v-if="activeAction" class="action-panel" @submit.prevent="submitAction">
          <h3>{{ {
            activate: '试用转正',
            change: '套餐变更',
            seats: '调整席位',
            items: '加购 / 移除单元',
            renew: '手工续费',
            suspend: '停用订阅',
            resume: '恢复订阅',
            cancel: '取消订阅'
          }[activeAction] }}</h3>

          <template v-if="activeAction === 'change'">
            <div class="form-grid">
              <label class="field">
                <span>目标套餐</span>
                <select v-model="actionForm.targetPlanCode" required>
                  <option v-for="plan in plans" :key="plan.planCode" :value="plan.planCode">
                    {{ plan.planName }}（{{ plan.planCode }} / {{ plan.edition }}）
                  </option>
                </select>
              </label>
              <label class="field">
                <span>目标版本</span>
                <input v-model="actionForm.targetPlanVersion" type="number" min="1" placeholder="缺省最新发布" />
              </label>
              <label class="field">
                <span>生效方式</span>
                <select v-model="actionForm.effectiveMode" :disabled="willDowngrade">
                  <option v-for="mode in EFFECTIVE_MODES" :key="mode.value" :value="mode.value">{{ mode.label }}</option>
                </select>
              </label>
              <label class="field">
                <span>目标席位</span>
                <input v-model.number="actionForm.seats" type="number" min="1" />
              </label>
              <label class="field field-wide">
                <span>原因</span>
                <input v-model="actionForm.reason" placeholder="变更原因（审计留痕）" />
              </label>
            </div>
            <p v-if="willDowngrade" class="alert warn">
              目标套餐低于当前版本类型，按设计文档降级写入 subscription_change，下期生效，当期权益保留。
            </p>
          </template>

          <template v-else-if="activeAction === 'seats'">
            <div class="form-grid">
              <label class="field">
                <span>目标席位（当前 {{ subscription.seats }}）</span>
                <input v-model.number="actionForm.seats" type="number" min="1" required />
              </label>
              <label class="field">
                <span>生效方式</span>
                <select v-model="actionForm.effectiveMode">
                  <option v-for="mode in EFFECTIVE_MODES" :key="mode.value" :value="mode.value">{{ mode.label }}</option>
                </select>
              </label>
              <label class="field field-wide">
                <span>原因</span>
                <input v-model="actionForm.reason" placeholder="席位调整原因" />
              </label>
            </div>
            <p class="muted" style="font-size: 12px;">
              席位不能低于当前活跃席位，也不能超过套餐 maxSeats；超限返回 409 FL120601。
            </p>
          </template>

          <template v-else-if="activeAction === 'items'">
            <div class="form-grid">
              <label class="field">
                <span>单元</span>
                <select v-model="actionForm.itemCode" required>
                  <option value="" disabled>选择可加购单元</option>
                  <option v-for="unit in addonUnits" :key="unit.unitCode" :value="unit.unitCode">
                    {{ unit.unitCode }} · {{ unit.addonPrice }}
                  </option>
                </select>
              </label>
              <label class="field">
                <span>动作</span>
                <select v-model="actionForm.itemAction">
                  <option value="ADD">ADD 加购</option>
                  <option value="REMOVE">REMOVE 移除（下期生效）</option>
                </select>
              </label>
              <label class="field">
                <span>数量</span>
                <input v-model.number="actionForm.quantity" type="number" min="1" />
              </label>
              <label class="field">
                <span>生效方式</span>
                <select v-model="actionForm.effectiveMode">
                  <option v-for="mode in EFFECTIVE_MODES" :key="mode.value" :value="mode.value">{{ mode.label }}</option>
                </select>
              </label>
            </div>
            <p class="muted" style="font-size: 12px;">
              已包含单元不可加购；必选单元不可移除；不可加购返回 409 FL120602。
            </p>
          </template>

          <template v-else-if="activeAction === 'suspend'">
            <label class="field">
              <span>停用原因（必填）</span>
              <input v-model="actionForm.reason" required placeholder="欠费/违规/手工停用原因" />
            </label>
          </template>

          <template v-else-if="activeAction === 'cancel'">
            <p class="muted">
              取消将在当前账期结束（{{ formatDate(subscription.currentPeriodEnd) }}）生效，
              服务保留至到期；到期后订阅转为 EXPIRED。确认继续？
            </p>
          </template>

          <p v-else class="muted">
            {{ activeAction === 'renew' ? '将按当前套餐生成新账期并出具账单，确认继续？' : '确认执行该操作？' }}
          </p>

          <div class="form-actions">
            <button class="btn primary" type="submit" :disabled="saving">
              {{ saving ? '提交中…' : '确认执行' }}
            </button>
            <button class="btn" type="button" :disabled="saving" @click="activeAction = ''">取消</button>
          </div>
        </form>
      </section>
    </template>

    <template v-else>
      <section v-if="!notFound && error" class="card">
        <h2>订阅加载失败</h2>
        <p class="muted">{{ error }}</p>
        <button class="btn primary" type="button" @click="loadSubscription">重新加载</button>
      </section>
      <section v-else class="card">
        <div class="section-head-row">
          <h2>该租户暂无有效订阅</h2>
          <span class="pill tone-gray">FL120501</span>
        </div>
        <p class="muted">
          同一租户同一产品只允许一个非终态订阅。试用不是独立套餐，TRIAL 继承所选套餐权益与席位。
        </p>
        <form class="form-grid" style="margin-top: 16px;" @submit.prevent="createSubscription">
          <label class="field">
            <span>套餐</span>
            <select v-model="createForm.planCode" required>
              <option v-for="plan in plans" :key="plan.planCode" :value="plan.planCode">
                {{ plan.planName }}（{{ plan.planCode }} / {{ plan.edition }}）
              </option>
            </select>
          </label>
          <label class="field">
            <span>套餐版本</span>
            <input v-model="createForm.planVersion" type="number" min="1" placeholder="缺省最新发布" />
          </label>
          <label class="field">
            <span>购买席位</span>
            <input v-model.number="createForm.seats" type="number" min="1" required />
          </label>
          <label class="field">
            <span>试用天数（0–30，0 为正式）</span>
            <input v-model.number="createForm.trialDays" type="number" min="0" max="30" />
          </label>
          <label class="field">
            <span>计费周期</span>
            <select v-model="createForm.billingCycle">
              <option value="">按套餐默认</option>
              <option value="MONTH">MONTH 按月</option>
              <option value="YEAR">YEAR 按年</option>
            </select>
          </label>
          <label class="field">
            <span>订阅来源</span>
            <select v-model="createForm.source">
              <option value="ADMIN">ADMIN 管理端</option>
              <option value="SALES">SALES 销售</option>
              <option value="SUITE">SUITE 套件</option>
            </select>
          </label>
          <label class="field field-wide">
            <span>校验套件（逗号分隔，可选）</span>
            <input v-model="createForm.suites" placeholder="S1,S3" />
          </label>
          <label class="checkbox-field">
            <input v-model="createForm.autoRenew" type="checkbox" />
            自动续费
          </label>
          <div class="form-actions">
            <button class="btn primary" type="submit" :disabled="saving">
              {{ saving ? '开通中…' : createForm.trialDays > 0 ? '开通试用订阅' : '开通正式订阅' }}
            </button>
          </div>
        </form>
      </section>
    </template>
  </AdminShell>
</template>
