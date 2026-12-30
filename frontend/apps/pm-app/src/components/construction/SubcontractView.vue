<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import DrawerShell from '../DrawerShell.vue'
import { PM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { compactCurrency, currency, dateText, percent, today } from '../../format'

const props = defineProps({
  project: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('pm')

const state = reactive({
  loading: true,
  error: '',
  subcontracts: [],
  measurements: [],
  settlements: [],
  detailLoading: false
})
const selected = ref(null)
const dialog = reactive({ type: '', error: '' })
const saving = ref(false)
const form = reactive({
  subcontractNo: '',
  name: '',
  supplierName: '',
  contractAmount: 0,
  retentionRate: 5,
  signedOn: today(),
  remark: '',
  period: today().slice(0, 7),
  quantity: 1,
  amount: 0,
  measuredOn: today(),
  deductionAmount: 0,
  settlementRetentionRate: 5
})

const notes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.COST_WRITE]))

const summary = computed(() => {
  const row = selected.value
  return {
    contract: row?.contractAmount || 0,
    measured: row?.measuredAmount || 0,
    settled: row?.settledAmount || 0,
    remaining: row?.remainingAmount || 0,
    payable: state.measurements.filter(item => item.status === 'CONFIRMED')
      .reduce((total, item) => total + Number(item.payableAmount || 0), 0)
  }
})

async function loadSubcontracts() {
  state.loading = true
  state.error = ''
  try {
    state.subcontracts = await client.value.subcontracts(props.project.id) || []
    const exists = selected.value && state.subcontracts.some(item => item.id === selected.value.id)
    if (!exists) {
      selected.value = state.subcontracts[0] || null
    } else {
      selected.value = state.subcontracts.find(item => item.id === selected.value.id)
    }
    await loadDetail()
  } catch (error) {
    state.error = error.message || '分包合同加载失败'
    state.subcontracts = []
    selected.value = null
  } finally {
    state.loading = false
  }
}

async function loadDetail() {
  if (!selected.value) {
    state.measurements = []
    state.settlements = []
    return
  }
  state.detailLoading = true
  try {
    const [measurements, settlements] = await Promise.all([
      client.value.subcontractMeasurements(selected.value.id),
      client.value.subcontractSettlements(selected.value.id)
    ])
    state.measurements = measurements || []
    state.settlements = settlements || []
  } catch (error) {
    showToast(error.message || '分包明细加载失败')
    state.measurements = []
    state.settlements = []
  } finally {
    state.detailLoading = false
  }
}

async function selectSubcontract(row) {
  selected.value = row
  await loadDetail()
}

function openSubcontract() {
  form.subcontractNo = ''
  form.name = ''
  form.supplierName = ''
  form.contractAmount = 0
  form.retentionRate = 5
  form.signedOn = today()
  form.remark = ''
  dialog.type = 'subcontract'
  dialog.error = ''
}

function openMeasurement() {
  form.period = today().slice(0, 7)
  form.quantity = 1
  form.amount = 0
  form.measuredOn = today()
  form.remark = ''
  dialog.type = 'measurement'
  dialog.error = ''
}

function openSettlement() {
  form.period = today().slice(0, 7)
  form.amount = 0
  form.deductionAmount = 0
  form.settlementRetentionRate = Number(selected.value?.retentionRate || 0.05) * 100
  form.remark = ''
  dialog.type = 'settlement'
  dialog.error = ''
}

async function submitSubcontract() {
  dialog.error = ''
  if (!form.name.trim() || !form.supplierName.trim()) {
    dialog.error = '请填写分包合同名称与分包商'
    return
  }
  if (!(Number(form.contractAmount) > 0)) {
    dialog.error = '分包合同金额必须大于 0'
    return
  }
  saving.value = true
  try {
    await client.value.createSubcontract(props.project.id, {
      ...form,
      name: form.name.trim(),
      supplierName: form.supplierName.trim(),
      retentionRate: Number(form.retentionRate || 0) / 100
    })
    dialog.type = ''
    showToast('分包合同已建立')
    await loadSubcontracts()
  } catch (error) {
    dialog.error = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function submitMeasurement() {
  dialog.error = ''
  if (!(Number(form.amount) > 0)) {
    dialog.error = '分包计量金额必须大于 0'
    return
  }
  saving.value = true
  try {
    await client.value.createSubcontractMeasurement(selected.value.id, {
      period: form.period,
      quantity: Number(form.quantity || 0),
      amount: Number(form.amount || 0),
      measuredOn: form.measuredOn,
      remark: form.remark
    })
    dialog.type = ''
    showToast('分包计量单已保存为草稿')
    await loadSubcontracts()
  } catch (error) {
    dialog.error = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function submitSettlement() {
  dialog.error = ''
  if (!(Number(form.amount) > 0)) {
    dialog.error = '结算金额必须大于 0'
    return
  }
  saving.value = true
  try {
    await client.value.createSubcontractSettlement(selected.value.id, {
      period: form.period,
      amount: Number(form.amount || 0),
      deductionAmount: Number(form.deductionAmount || 0),
      retentionRate: Number(form.settlementRetentionRate || 0) / 100,
      remark: form.remark
    })
    dialog.type = ''
    showToast('分包结算单已保存为草稿')
    await loadSubcontracts()
  } catch (error) {
    dialog.error = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function confirmMeasurement(row) {
  try {
    await client.value.confirmSubcontractMeasurement(row.id)
    showToast('分包计量已确认')
    await loadSubcontracts()
  } catch (error) {
    showToast(error.message || '确认失败')
  }
}

async function confirmSettlement(row) {
  try {
    await client.value.confirmSubcontractSettlement(row.id)
    showToast('分包结算已确认')
    await loadSubcontracts()
  } catch (error) {
    showToast(error.message || '确认失败')
  }
}

watch(() => props.project.id, loadSubcontracts)
onMounted(loadSubcontracts)
</script>

<template>
  <section class="pm-stack">
    <div class="pm-stat-grid">
      <div class="pm-stat">
        <span class="pm-stat-label">分包合同额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.contract) }}</strong>
        <div class="pm-stat-foot"><span>{{ state.subcontracts.length }} 份合同</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已确认计量</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.measured) }}</strong>
        <div class="pm-stat-foot"><span>可结算依据</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已结算</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.settled) }}</strong>
        <div class="pm-stat-foot"><span>已确认结算单</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">剩余可结算</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.remaining) }}</strong>
        <div class="pm-stat-foot"><span>应付 {{ compactCurrency(summary.payable) }}</span></div>
      </div>
    </div>

    <div class="pm-toolbar">
      <span class="pm-muted" style="font-size: 11.5px;">
        分包计量确认后才能结算；结算扣除质保金与扣款后形成应付。
      </span>
      <button v-if="canWrite" class="pm-btn small copper" type="button" @click="openSubcontract">
        + 新增分包合同
      </button>
    </div>

    <StatusState v-if="state.loading" state="loading" title="正在加载分包合同…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="分包合同加载失败"
      :description="state.error"
      @retry="loadSubcontracts"
    />
    <StatusState
      v-else-if="!state.subcontracts.length"
      state="empty"
      title="暂无分包合同"
      description="建立分包合同后，可按期登记分包计量并办理结算。"
    />

    <template v-else>
      <div class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">分包合同台账</h3>
          <span class="pm-muted" style="font-size: 11.5px;">选择合同查看计量与结算明细</span>
        </div>
        <div class="pm-card-body">
          <div class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>分包合同</th>
                  <th>分包商</th>
                  <th class="is-right">合同金额</th>
                  <th class="is-right">已计量</th>
                  <th class="is-right">已结算</th>
                  <th class="is-right">剩余</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="row in state.subcontracts"
                  :key="row.id"
                  class="pm-row-select"
                  :class="{ 'is-selected': row.id === selected?.id }"
                  @click="selectSubcontract(row)"
                >
                  <td>
                    <span class="pm-cell-main">{{ row.name }}</span>
                    <span class="pm-cell-sub"><span class="pm-cell-no">{{ row.subcontractNo }}</span> · 签订 {{ dateText(row.signedOn) }}</span>
                  </td>
                  <td>{{ row.supplierName }}</td>
                  <td class="is-right">{{ currency(row.contractAmount) }}</td>
                  <td class="is-right">{{ currency(row.measuredAmount) }}</td>
                  <td class="is-right">{{ currency(row.settledAmount) }}</td>
                  <td class="is-right">{{ currency(row.remainingAmount) }}</td>
                  <td><StatusBadge kind="subcontract" :value="row.status" /></td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <template v-if="selected">
        <div class="pm-card">
          <div class="pm-card-head">
            <h3 class="pm-card-title">{{ selected.name }} · 分包计量</h3>
            <button v-if="canWrite" class="pm-btn small" type="button" @click="openMeasurement">+ 登记计量</button>
          </div>
          <div class="pm-card-body">
            <StatusState v-if="state.detailLoading" state="loading" title="正在加载分包计量…" />
            <StatusState
              v-else-if="!state.measurements.length"
              state="empty"
              title="暂无分包计量"
              description="按合同约定登记本期完成量与计量金额，确认后进入可结算金额。"
            />
            <div v-else class="pm-table-wrap">
              <table class="pm-table">
                <thead>
                  <tr>
                    <th>计量单号</th>
                    <th>期间</th>
                    <th class="is-right">数量</th>
                    <th class="is-right">计量金额</th>
                    <th class="is-right">质保金</th>
                    <th class="is-right">应付</th>
                    <th>状态</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in state.measurements" :key="row.id">
                    <td>
                      <span class="pm-cell-main">{{ row.measureNo }}</span>
                      <span class="pm-cell-sub">计量日 {{ dateText(row.measuredOn) }}</span>
                    </td>
                    <td>{{ row.period }}</td>
                    <td class="is-right">{{ row.quantity }}</td>
                    <td class="is-right">{{ currency(row.amount) }}</td>
                    <td class="is-right">{{ currency(row.retentionAmount) }}</td>
                    <td class="is-right">{{ currency(row.payableAmount) }}</td>
                    <td><StatusBadge kind="confirm" :value="row.status" /></td>
                    <td>
                      <button
                        v-if="canWrite && row.status === 'DRAFT'"
                        class="pm-link"
                        type="button"
                        @click="confirmMeasurement(row)"
                      >确认</button>
                      <span v-else class="pm-muted">—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>

        <div class="pm-card">
          <div class="pm-card-head">
            <h3 class="pm-card-title">{{ selected.name }} · 分包结算</h3>
            <button v-if="canWrite" class="pm-btn small" type="button" @click="openSettlement">+ 登记结算</button>
          </div>
          <div class="pm-card-body">
            <StatusState v-if="state.detailLoading" state="loading" title="正在加载分包结算…" />
            <StatusState
              v-else-if="!state.settlements.length"
              state="empty"
              title="暂无分包结算"
              description="结算金额不得超过已确认计量金额，确认后计入已结算与应付。"
            />
            <div v-else class="pm-table-wrap">
              <table class="pm-table">
                <thead>
                  <tr>
                    <th>结算单号</th>
                    <th>期间</th>
                    <th class="is-right">结算金额</th>
                    <th class="is-right">扣款</th>
                    <th class="is-right">质保金</th>
                    <th class="is-right">应付</th>
                    <th>状态</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in state.settlements" :key="row.id">
                    <td>
                      <span class="pm-cell-main">{{ row.settlementNo }}</span>
                      <span class="pm-cell-sub">{{ row.confirmedBy || '待确认' }}</span>
                    </td>
                    <td>{{ row.period }}</td>
                    <td class="is-right">{{ currency(row.amount) }}</td>
                    <td class="is-right">{{ currency(row.deductionAmount) }}</td>
                    <td class="is-right">{{ currency(row.retentionAmount) }}</td>
                    <td class="is-right">{{ currency(row.payableAmount) }}</td>
                    <td><StatusBadge kind="confirm" :value="row.status" /></td>
                    <td>
                      <button
                        v-if="canWrite && row.status === 'DRAFT'"
                        class="pm-link"
                        type="button"
                        @click="confirmSettlement(row)"
                      >确认</button>
                      <span v-else class="pm-muted">—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </template>
    </template>

    <PermissionNote
      :notes="notes"
      title="分包合同维护入口已按权限收起"
      description="当前角色可查看分包计量与结算，维护需要以下授权："
    />

    <DrawerShell
      v-if="dialog.type === 'subcontract'"
      title="新增分包合同"
      :subtitle="`${project.no} · ${project.name}`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">分包合同编号</span>
          <input v-model="form.subcontractNo" class="pm-input" type="text" maxlength="40" placeholder="留空自动生成" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">签订日期</span>
          <input v-model="form.signedOn" class="pm-input" type="date" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">分包合同名称</span>
          <input v-model="form.name" class="pm-input" type="text" maxlength="120" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">分包商</span>
          <input v-model="form.supplierName" class="pm-input" type="text" maxlength="120" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">合同金额（元）</span>
          <input v-model.number="form.contractAmount" class="pm-input" type="number" min="0" step="0.01" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">质保金比例（%）</span>
          <input v-model.number="form.retentionRate" class="pm-input" type="number" min="0" max="100" step="0.01" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">备注</span>
          <input v-model="form.remark" class="pm-input" type="text" maxlength="120" />
        </label>
      </div>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitSubcontract">
          {{ saving ? '保存中…' : '保存合同' }}
        </button>
      </template>
    </DrawerShell>

    <DrawerShell
      v-if="dialog.type === 'measurement'"
      title="登记分包计量"
      :subtitle="`${selected?.name || ''} · 合同 ${currency(selected?.contractAmount || 0)}`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">期间</span>
          <input v-model="form.period" class="pm-input" type="month" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">计量日期</span>
          <input v-model="form.measuredOn" class="pm-input" type="date" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">完成数量</span>
          <input v-model.number="form.quantity" class="pm-input" type="number" min="0" step="0.0001" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">计量金额（元）</span>
          <input v-model.number="form.amount" class="pm-input" type="number" min="0" step="0.01" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">备注</span>
          <input v-model="form.remark" class="pm-input" type="text" maxlength="120" />
        </label>
      </div>
      <p class="pm-form-foot">
        质保金按 {{ percent(selected?.retentionRate || 0) }} 暂扣；确认后计入已计量金额。
      </p>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitMeasurement">
          {{ saving ? '保存中…' : '保存草稿' }}
        </button>
      </template>
    </DrawerShell>

    <DrawerShell
      v-if="dialog.type === 'settlement'"
      title="登记分包结算"
      :subtitle="`${selected?.name || ''} · 剩余可结算 ${currency(summary.remaining)}`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">期间</span>
          <input v-model="form.period" class="pm-input" type="month" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">结算金额（元）</span>
          <input v-model.number="form.amount" class="pm-input" type="number" min="0" step="0.01" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">扣款金额（元）</span>
          <input v-model.number="form.deductionAmount" class="pm-input" type="number" min="0" step="0.01" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">质保金比例（%）</span>
          <input v-model.number="form.settlementRetentionRate" class="pm-input" type="number" min="0" max="100" step="0.01" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">备注</span>
          <input v-model="form.remark" class="pm-input" type="text" maxlength="120" />
        </label>
      </div>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitSettlement">
          {{ saving ? '保存中…' : '保存草稿' }}
        </button>
      </template>
    </DrawerShell>
  </section>
</template>
