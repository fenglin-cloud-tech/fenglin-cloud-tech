<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { treasuryInstructionActionState } from './actions'
import {
  TREASURY_INSTRUCTION_STATUSES,
  TREASURY_INSTRUCTION_TYPES,
  TREASURY_PAY_METHODS,
  treasuryInstructionStatusMeta,
  treasuryInstructionTypeMeta,
  treasuryPayMethodLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ type: 'ALL', status: 'ALL' })
const createOpen = ref(false)
const createError = ref('')
const creating = ref(false)
const form = ref(defaultForm())
const exec = ref({ open: false, target: null, comment: '', error: '', saving: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => props.permissions.includes(permission))

function defaultForm() {
  return {
    type: 'PAYMENT',
    counterparty: '',
    accountName: '上海丰麟数字科技股份有限公司',
    accountNo: '1001 **** **** 8821',
    bank: '中国工商银行上海分行营业部',
    amount: 100000,
    currency: 'CNY',
    method: 'WIRE',
    plannedDate: '2026-12-18',
    memo: ''
  }
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function stateOf(item) {
  return treasuryInstructionActionState(item, { can: can.value })
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.treasuryInstructions(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '收付款指令加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { type: 'ALL', status: 'ALL' }
  load()
}

function openCreate() {
  form.value = defaultForm()
  createError.value = ''
  creating.value = false
  createOpen.value = true
}

async function save(submitFlag) {
  if (!form.value.counterparty) {
    createError.value = '请填写收付款对方'
    return
  }
  if (!(Number(form.value.amount) > 0)) {
    createError.value = '指令金额必须大于 0'
    return
  }
  creating.value = true
  createError.value = ''
  try {
    const saved = await props.client.createTreasuryInstruction({ ...form.value, submit: submitFlag })
    createOpen.value = false
    showToast(submitFlag ? `指令 ${saved?.no || ''} 已提交待执行` : `指令 ${saved?.no || ''} 已保存为草稿`)
    await load()
    emit('changed', '')
  } catch (e) {
    createError.value = e.message || '指令保存失败'
  } finally {
    creating.value = false
  }
}

async function submitInstruction(item) {
  const state = stateOf(item).submit
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  try {
    await props.client.submitTreasuryInstruction(item.id)
    showToast(`指令 ${item.no} 已提交，等待执行`)
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '指令提交失败')
  }
}

function openExecute(item) {
  const state = stateOf(item).execute
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  exec.value = { open: true, target: item, comment: '', error: '', saving: false }
}

async function confirmExecute() {
  const target = exec.value.target
  if (!target) {
    return
  }
  exec.value.saving = true
  exec.value.error = ''
  try {
    await props.client.executeTreasuryInstruction(target.id, { comment: exec.value.comment })
    exec.value.open = false
    showToast(`指令 ${target.no} 已执行，银企直连回单已登记`)
    await load()
    emit('changed', '')
  } catch (e) {
    exec.value.error = e.message || '指令执行失败'
  } finally {
    exec.value.saving = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>指令类型</span>
          <select v-model="filters.type" aria-label="按指令类型筛选">
            <option value="ALL">全部类型</option>
            <option v-for="item in TREASURY_INSTRUCTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>指令状态</span>
          <select v-model="filters.status" aria-label="按指令状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in TREASURY_INSTRUCTION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          待执行 <b>{{ list.summary.pending || 0 }}</b> 笔 / <b>{{ money(list.summary.pendingAmount) }}</b> · 已执行 <b>{{ list.summary.executed || 0 }}</b> 笔 · 失败 <b class="fin-danger-text">{{ list.summary.failed || 0 }}</b> 笔
        </div>
        <span class="fin-badge" :class="can('fin:treasury:execute') ? 'tone-ok' : 'tone-warn'">
          {{ can('fin:treasury:execute') ? '可执行银企指令' : '不可执行（缺少 fin:treasury:execute）' }}
        </span>
        <button class="fin-btn primary" type="button" :disabled="!can('fin:treasury:write')" :title="can('fin:treasury:write') ? '' : '缺少 fin:treasury:write 权限'" @click="openCreate">
          新建收付款指令
        </button>
      </div>
      <p v-if="!can('fin:treasury:write')" class="fin-perm-hint">新建指令已禁用：缺少 <code>fin:treasury:write</code> 权限。</p>
      <p v-if="!can('fin:treasury:execute')" class="fin-perm-hint">执行按钮已隐藏：缺少 <code>fin:treasury:execute</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载收付款指令…" />
      <StatusState v-else-if="list.error" state="error" title="指令加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="没有符合条件的收付款指令" description="调整类型或状态后重新查询。" />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>指令编号</th>
              <th>类型 / 对方</th>
              <th>付款账户</th>
              <th class="right">金额</th>
              <th>计划日期</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.maker }}<template v-if="item.approver"> → {{ item.approver }}</template></span>
              </td>
              <td>
                <span class="fin-badge" :class="`tone-${treasuryInstructionTypeMeta(item.type).tone}`">
                  {{ treasuryInstructionTypeMeta(item.type).label }}
                </span>
                <span class="fin-cell-sub fin-muted">{{ item.counterparty }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.bank }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.accountNo }}</span>
              </td>
              <td class="right fin-num">{{ item.currency }} {{ money(item.amount) }}</td>
              <td>
                <span class="fin-cell-main">{{ item.plannedDate }}</span>
                <span class="fin-cell-sub fin-muted">{{ treasuryPayMethodLabel(item.method) }}</span>
              </td>
              <td>
                <StatusBadge
                  :label="treasuryInstructionStatusMeta(item.status).label"
                  :tone="treasuryInstructionStatusMeta(item.status).tone"
                />
                <span v-if="item.bankRef" class="fin-cell-sub fin-muted">{{ item.bankRef }}</span>
              </td>
              <td class="right">
                <button
                  v-if="stateOf(item).submit.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).submit.allowed"
                  :title="stateOf(item).submit.reason"
                  @click="submitInstruction(item)"
                >
                  提交
                </button>
                <button
                  v-if="stateOf(item).execute.visible"
                  class="fin-btn small primary"
                  type="button"
                  :disabled="!stateOf(item).execute.allowed"
                  :title="stateOf(item).execute.reason"
                  @click="openExecute(item)"
                >
                  执行
                </button>
                <span v-if="!stateOf(item).submit.visible && !stateOf(item).execute.visible" class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="createOpen" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="新建收付款指令">
        <div class="fin-modal-head">
          <div>
            <h3>新建收付款指令</h3>
            <p class="fin-modal-sub fin-muted">提交后进入资金审批，执行时经银企直连发送银行。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>指令类型</span>
              <select v-model="form.type">
                <option v-for="item in TREASURY_INSTRUCTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>对方单位 / 个人</span>
              <input v-model="form.counterparty" type="text" placeholder="收款方或付款方名称" />
            </label>
            <label class="fin-field">
              <span>金额</span>
              <input v-model.number="form.amount" type="number" min="0" step="1000" />
            </label>
            <label class="fin-field">
              <span>币种</span>
              <select v-model="form.currency">
                <option value="CNY">CNY 人民币</option>
                <option value="USD">USD 美元</option>
                <option value="EUR">EUR 欧元</option>
              </select>
            </label>
            <label class="fin-field">
              <span>付款账户</span>
              <select v-model="form.accountNo">
                <option value="1001 **** **** 8821">工商银行 1001 **** 8821</option>
                <option value="3105 **** **** 3102">建设银行 3105 **** 3102</option>
                <option value="1219 **** **** 6745">招商银行 1219 **** 6745</option>
                <option value="4380 **** **** 9902">中国银行 4380 **** 9902（工资专户）</option>
              </select>
            </label>
            <label class="fin-field">
              <span>支付方式</span>
              <select v-model="form.method">
                <option v-for="item in TREASURY_PAY_METHODS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>计划日期</span>
              <input v-model="form.plannedDate" type="date" />
            </label>
            <label class="fin-field">
              <span>用途摘要</span>
              <input v-model="form.memo" type="text" placeholder="如：12 月货款" />
            </label>
          </div>
          <p v-if="createError" class="fin-form-error">{{ createError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="createOpen = false">取消</button>
          <button class="fin-btn" type="button" :disabled="creating" @click="save(false)">保存草稿</button>
          <button class="fin-btn primary" type="button" :disabled="creating" @click="save(true)">
            {{ creating ? '提交中…' : '保存并提交' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="exec.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="执行收付款指令">
        <div class="fin-modal-head">
          <div>
            <h3>执行收付款指令</h3>
            <p class="fin-modal-sub fin-muted">
              {{ exec.target?.no }} · {{ exec.target?.counterparty }} · {{ exec.target?.currency }} {{ money(exec.target?.amount) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="exec.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>执行说明</span>
              <input v-model="exec.comment" type="text" placeholder="如：已核验头寸与账户状态" />
            </label>
          </div>
          <p class="fin-muted">执行后指令状态变为「已执行」，登记银行流水号并回写资金计划实际数。</p>
          <p v-if="exec.error" class="fin-form-error">{{ exec.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="exec.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="exec.saving" @click="confirmExecute">
            {{ exec.saving ? '执行中…' : '确认执行' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
