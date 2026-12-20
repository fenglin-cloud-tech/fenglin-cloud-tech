<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import DrawerShell from '../DrawerShell.vue'
import ApprovalDialog from '../ApprovalDialog.vue'
import { CHANGE_ORDER_TYPES, PM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { compactCurrency, currency, dateText, percent, round2 } from '../../format'

const props = defineProps({
  project: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('pm')

const state = reactive({
  loading: true,
  error: '',
  boqItems: [],
  changeOrders: [],
  wbsNodes: []
})
const filters = reactive({ keyword: '', status: '' })
const dialog = reactive({ type: '', error: '' })
const saving = ref(false)
const boqForm = reactive({
  itemCode: '',
  name: '',
  unit: '项',
  quantity: 1,
  unitPrice: 0,
  wbsId: '',
  remark: ''
})
const changeForm = reactive({
  changeType: 'CHANGE',
  title: '',
  reason: '',
  boqItemId: '',
  quantityDelta: 0,
  amount: 0
})
const approval = reactive({ open: false, row: null, error: '' })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.PROJECT_WRITE]))

const summary = computed(() => {
  const items = state.boqItems
  const contract = items.reduce((total, item) => total + Number(item.amount || 0), 0)
  const measured = items.reduce((total, item) =>
    total + Number(item.measuredQuantity || 0) * Number(item.unitPrice || 0), 0)
  const changeApproved = state.changeOrders
    .filter(item => item.status === 'APPROVED')
    .reduce((total, item) => total + Number(item.amount || 0), 0)
  const changePending = state.changeOrders
    .filter(item => item.status === 'SUBMITTED')
    .reduce((total, item) => total + Number(item.amount || 0), 0)
  const total = contract + changeApproved
  return {
    contract,
    changeApproved,
    changePending,
    measured,
    remaining: Math.max(0, total - measured),
    percent: total > 0 ? measured / total : 0
  }
})

const visibleItems = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return state.boqItems.filter(item =>
    (!filters.status || item.status === filters.status)
    && (!keyword || [item.itemCode, item.name, item.wbsId]
      .some(value => String(value || '').toLowerCase().includes(keyword))))
})

const visibleChanges = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return state.changeOrders.filter(item => {
    const statusMatches = !filters.status
      || (!['ACTIVE', 'CLOSED'].includes(filters.status) && item.status === filters.status)
    const keywordMatches = !keyword || [item.changeNo, item.title, item.reason, item.boqItemName]
      .some(value => String(value || '').toLowerCase().includes(keyword))
    return statusMatches && keywordMatches
  })
})

function wbsLabel(wbsId) {
  const node = state.wbsNodes.find(item => item.id === wbsId)
  return node ? `${node.code} ${node.name}` : '—'
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [boqItems, changeOrders, wbsNodes] = await Promise.all([
      client.value.boqItems(props.project.id),
      client.value.changeOrders(props.project.id),
      client.value.wbsNodes(props.project.id).catch(() => [])
    ])
    state.boqItems = boqItems || []
    state.changeOrders = changeOrders || []
    state.wbsNodes = wbsNodes || []
  } catch (error) {
    state.error = error.message || 'BOQ 加载失败'
    state.boqItems = []
    state.changeOrders = []
  } finally {
    state.loading = false
  }
}

function openBoq() {
  const count = state.boqItems.length + 1
  boqForm.itemCode = `BOQ-${String(count).padStart(2, '0')}`
  boqForm.name = ''
  boqForm.unit = '项'
  boqForm.quantity = 1
  boqForm.unitPrice = 0
  boqForm.wbsId = state.wbsNodes[0]?.id || ''
  boqForm.remark = ''
  dialog.type = 'boq'
  dialog.error = ''
}

function openChange() {
  changeForm.changeType = 'CHANGE'
  changeForm.title = ''
  changeForm.reason = ''
  changeForm.boqItemId = state.boqItems[0]?.id || ''
  changeForm.quantityDelta = 0
  changeForm.amount = 0
  dialog.type = 'change'
  dialog.error = ''
}

async function submitBoq() {
  dialog.error = ''
  if (!boqForm.itemCode.trim() || !boqForm.name.trim()) {
    dialog.error = '请填写清单编码与名称'
    return
  }
  if (!(Number(boqForm.quantity) > 0)) {
    dialog.error = '工程量必须大于 0'
    return
  }
  saving.value = true
  try {
    await client.value.createBoqItem(props.project.id, {
      ...boqForm,
      itemCode: boqForm.itemCode.trim(),
      name: boqForm.name.trim()
    })
    dialog.type = ''
    showToast('清单项已新增')
    await load()
  } catch (error) {
    dialog.error = error.message || '新增失败'
  } finally {
    saving.value = false
  }
}

async function submitChange() {
  dialog.error = ''
  if (!changeForm.title.trim()) {
    dialog.error = '请填写变更签证标题'
    return
  }
  if (!(Number(changeForm.amount) > 0)) {
    dialog.error = '变更金额必须大于 0'
    return
  }
  saving.value = true
  try {
    await client.value.createChangeOrder(props.project.id, {
      ...changeForm,
      title: changeForm.title.trim()
    })
    dialog.type = ''
    showToast('变更签证已保存为草稿')
    await load()
  } catch (error) {
    dialog.error = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function submitChangeOrder(row) {
  try {
    await client.value.submitChangeOrder(row.id)
    showToast('变更签证已提交审批')
    await load()
  } catch (error) {
    showToast(error.message || '提交失败')
  }
}

function openApproval(row) {
  approval.open = true
  approval.row = row
  approval.error = ''
}

async function decide(payload) {
  approval.error = ''
  try {
    await client.value.decideChangeOrder(approval.row.id, payload)
    approval.open = false
    showToast(payload.decision === 'REJECT' ? '变更签证已驳回' : '变更签证已批准')
    await load()
  } catch (error) {
    approval.error = error.message || '审批失败'
  }
}

watch(() => props.project.id, load)
onMounted(load)
</script>

<template>
  <section class="pm-stack">
    <div class="pm-stat-grid cols-5">
      <div class="pm-stat">
        <span class="pm-stat-label">清单金额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.contract) }}</strong>
        <div class="pm-stat-foot"><span>{{ state.boqItems.length }} 项</span><span class="pm-muted">合同清单</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已批准变更</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.changeApproved) }}</strong>
        <div class="pm-stat-foot"><span>待审批 {{ compactCurrency(summary.changePending) }}</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已计量金额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.measured) }}</strong>
        <div class="pm-stat-foot"><span>按已批准计量单</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">剩余可计量</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.remaining) }}</strong>
        <div class="pm-stat-foot"><span>含批准变更</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">清单计量率</span>
        <strong class="pm-stat-value">{{ percent(summary.percent) }}</strong>
        <div class="pm-stat-foot"><span>已计量 / 清单 + 变更</span></div>
      </div>
    </div>

    <div class="pm-toolbar">
      <div style="display: flex; gap: 10px; align-items: flex-end; flex-wrap: wrap;">
        <label class="pm-field" style="margin: 0;">
          <span class="pm-field-label">搜索</span>
          <input v-model="filters.keyword" class="pm-input" type="search" placeholder="清单编码、名称、变更标题" />
        </label>
        <label class="pm-field" style="margin: 0;">
          <span class="pm-field-label">状态</span>
          <select v-model="filters.status" class="pm-select" aria-label="清单或变更状态">
            <option value="">全部</option>
            <option value="ACTIVE">计量中</option>
            <option value="CLOSED">已关闭</option>
            <option value="DRAFT">草稿</option>
            <option value="SUBMITTED">待审批</option>
            <option value="APPROVED">已批准</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </label>
      </div>
      <div style="display: flex; gap: 8px;">
        <button v-if="canWrite" class="pm-btn small copper" type="button" @click="openBoq">+ 新增清单项</button>
        <button v-if="canWrite" class="pm-btn small" type="button" @click="openChange">+ 变更签证</button>
      </div>
    </div>

    <StatusState v-if="state.loading" state="loading" title="正在加载 BOQ 与变更签证…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="BOQ 数据加载失败"
      :description="state.error"
      @retry="load"
    />

    <template v-else>
      <div class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">工程量清单 BOQ <em>{{ visibleItems.length }} 项</em></h3>
          <span class="pm-muted" style="font-size: 11.5px;">合同量 + 批准变更量 = 可计量总量</span>
        </div>
        <div class="pm-card-body">
          <StatusState
            v-if="!visibleItems.length"
            state="empty"
            title="暂无清单项"
            description="按 WBS 建立工程量清单后，月度计量单从清单中选取本期完成量。"
          />
          <div v-else class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>清单编码 / 名称</th>
                  <th>WBS</th>
                  <th class="is-right">合同量</th>
                  <th class="is-right">单价</th>
                  <th class="is-right">清单金额</th>
                  <th class="is-right">已计量</th>
                  <th class="is-right">剩余</th>
                  <th style="min-width: 130px;">计量率</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in visibleItems" :key="item.id">
                  <td>
                    <span class="pm-cell-main">{{ item.name }}</span>
                    <span class="pm-cell-sub"><span class="pm-cell-no">{{ item.itemCode }}</span> · {{ item.unit }}</span>
                  </td>
                  <td class="pm-muted" style="font-size: 11.5px;">{{ wbsLabel(item.wbsId) }}</td>
                  <td class="is-right">{{ item.contractQuantity }}</td>
                  <td class="is-right">{{ currency(item.unitPrice) }}</td>
                  <td class="is-right">{{ currency(item.amount) }}</td>
                  <td class="is-right">{{ item.measuredQuantity }}</td>
                  <td class="is-right">{{ item.remainingQuantity }}</td>
                  <td>
                    <div class="pm-progress"><span :style="`width: ${Math.min(100, item.measuredPercent * 100)}%`"></span></div>
                    <span class="pm-cell-sub">{{ percent(item.measuredPercent) }}</span>
                  </td>
                  <td><StatusBadge kind="boq" :value="item.status" /></td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">变更与现场签证 <em>{{ visibleChanges.length }} 条</em></h3>
          <span class="pm-muted" style="font-size: 11.5px;">仅已批准变更计入产值与可计量总量</span>
        </div>
        <div class="pm-card-body">
          <StatusState
            v-if="!visibleChanges.length"
            state="empty"
            title="暂无变更签证"
            description="设计变更与现场签证经审批后计入项目产值与清单可计量量。"
          />
          <div v-else class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>变更编号 / 标题</th>
                  <th>类型</th>
                  <th>关联清单</th>
                  <th class="is-right">变更金额</th>
                  <th class="is-right">工程量增减</th>
                  <th>状态</th>
                  <th>提出 / 批准</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in visibleChanges" :key="row.id">
                  <td>
                    <span class="pm-cell-main">{{ row.title }}</span>
                    <span class="pm-cell-sub"><span class="pm-cell-no">{{ row.changeNo }}</span> · {{ row.reason || '—' }}</span>
                  </td>
                  <td><StatusBadge kind="changeOrderType" :value="row.changeType" /></td>
                  <td class="pm-muted" style="font-size: 11.5px;">{{ row.boqItemName || '—' }}</td>
                  <td class="is-right">{{ currency(row.amount) }}</td>
                  <td class="is-right">{{ row.quantityDelta || 0 }}</td>
                  <td><StatusBadge kind="changeOrder" :value="row.status" /></td>
                  <td class="pm-muted" style="font-size: 11.5px;">
                    {{ row.requesterName || '—' }}
                    <span v-if="row.approver"> · {{ row.approver }}</span>
                    <span class="pm-cell-sub">{{ row.decidedAt ? dateText(row.decidedAt) : '' }}</span>
                  </td>
                  <td>
                    <button
                      v-if="canWrite && ['DRAFT', 'REJECTED'].includes(row.status)"
                      class="pm-link"
                      type="button"
                      @click="submitChangeOrder(row)"
                    >提交</button>
                    <button
                      v-if="canWrite && row.status === 'SUBMITTED'"
                      class="pm-link"
                      type="button"
                      @click="openApproval(row)"
                    >审批</button>
                    <span v-if="!canWrite" class="pm-muted">只读</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </template>

    <PermissionNote
      :notes="notes"
      title="清单与变更维护入口已按权限收起"
      description="当前角色可查看 BOQ 与变更签证，维护和审批需要以下授权："
    />

    <DrawerShell
      v-if="dialog.type === 'boq'"
      title="新增工程量清单项"
      :subtitle="`${project.no} · ${project.name}`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">清单编码</span>
          <input v-model="boqForm.itemCode" class="pm-input" type="text" maxlength="40" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">单位</span>
          <input v-model="boqForm.unit" class="pm-input" type="text" maxlength="16" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">清单名称</span>
          <input v-model="boqForm.name" class="pm-input" type="text" maxlength="120" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">工程量</span>
          <input v-model.number="boqForm.quantity" class="pm-input" type="number" min="0.0001" step="0.0001" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">综合单价（元）</span>
          <input v-model.number="boqForm.unitPrice" class="pm-input" type="number" min="0" step="0.01" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">关联 WBS</span>
          <select v-model="boqForm.wbsId" class="pm-select" aria-label="关联 WBS">
            <option value="">不关联</option>
            <option v-for="item in state.wbsNodes" :key="item.id" :value="item.id">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">备注</span>
          <input v-model="boqForm.remark" class="pm-input" type="text" maxlength="120" />
        </label>
      </div>
      <p class="pm-form-foot">清单金额 {{ currency(round2(boqForm.quantity * boqForm.unitPrice)) }}</p>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitBoq">
          {{ saving ? '保存中…' : '保存清单项' }}
        </button>
      </template>
    </DrawerShell>

    <DrawerShell
      v-if="dialog.type === 'change'"
      title="新增变更 / 现场签证"
      :subtitle="`${project.no} · 提交后进入审批`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">类型</span>
          <select v-model="changeForm.changeType" class="pm-select" aria-label="变更类型">
            <option v-for="item in CHANGE_ORDER_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="pm-field">
          <span class="pm-field-label">关联清单项</span>
          <select v-model="changeForm.boqItemId" class="pm-select" aria-label="关联清单项">
            <option value="">不关联</option>
            <option v-for="item in state.boqItems" :key="item.id" :value="item.id">
              {{ item.itemCode }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">标题</span>
          <input v-model="changeForm.title" class="pm-input" type="text" maxlength="120" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">变更金额（元）</span>
          <input v-model.number="changeForm.amount" class="pm-input" type="number" min="0" step="0.01" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">工程量增减</span>
          <input v-model.number="changeForm.quantityDelta" class="pm-input" type="number" step="0.0001" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">变更原因</span>
          <textarea v-model="changeForm.reason" class="pm-textarea" rows="3" placeholder="变更依据、现场情况、客户指令文号"></textarea>
        </label>
      </div>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitChange">
          {{ saving ? '保存中…' : '保存草稿' }}
        </button>
      </template>
    </DrawerShell>

    <ApprovalDialog
      v-if="approval.open"
      title="审批变更签证"
      :subtitle="`${approval.row?.changeNo} · ${approval.row?.title}`"
      :error="approval.error"
      @close="approval.open = false"
      @submit="decide"
    />
  </section>
</template>
