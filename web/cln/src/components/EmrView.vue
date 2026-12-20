<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import {
  CLN_PERMISSIONS,
  emrActionState,
  orderActionState
} from '../permissions'
import {
  DIAGNOSIS_CERTAINTY,
  DIAGNOSIS_TYPES,
  MEDICAL_ITEM_CATEGORIES,
  ORDER_PRIORITIES,
  ORDER_TYPES
} from '../constants'
import { currency, dateTimeText } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  org: { type: Object, required: true },
  focus: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['navigate', 'notify'])

const canOrderWrite = computed(() => props.can(CLN_PERMISSIONS.ORDER_WRITE))
const canEmrWrite = computed(() => props.can(CLN_PERMISSIONS.EMR_WRITE))
const canEmrSign = computed(() => props.can(CLN_PERMISSIONS.EMR_SIGN))

const visits = reactive({
  items: [],
  loading: false,
  error: '',
  lookupId: '',
  realModeHint: ''
})

const active = reactive({
  visitId: '',
  visit: null,
  orders: [],
  documents: [],
  loading: false,
  error: '',
  documentId: '',
  ordersAvailable: false
})

const items = reactive({
  items: [],
  loading: false,
  error: '',
  keyword: ''
})

const orderForm = reactive({
  open: false,
  lines: [],
  loading: false,
  error: '',
  draft: {
    chargeItemId: '',
    orderType: 'LAB',
    quantity: 1,
    priority: 'ROUTINE',
    dosage: '',
    dosageUnit: '',
    frequency: '',
    route: '',
    days: '',
    clinicalNote: ''
  }
})

const emrForm = reactive({
  documentId: '',
  templateId: '',
  chiefComplaint: '',
  presentIllness: '',
  diagnosis: [{ icdCode: '', icdName: '', type: 'PRIMARY', certainty: 'CONFIRMED' }],
  revision: 0,
  saving: false,
  error: '',
  mode: 'create',
  templates: []
})

const selectedItem = computed(() =>
  items.items.find(item => item.itemId === orderForm.draft.chargeItemId)
)

const currentDocument = computed(() => active.documents[0] || null)
const emrState = computed(() => emrActionState(currentDocument.value || {}, { can: props.can }))
const canEditEmr = computed(() => {
  if (!currentDocument.value) {
    return canEmrWrite.value && Boolean(active.visit)
  }
  return emrState.value.edit.allowed
})

async function loadVisits() {
  visits.loading = true
  visits.error = ''
  visits.realModeHint = ''
  try {
    if (props.client.mock) {
      const page = await props.client.supplement.listVisits({ status: 'IN_PROGRESS', size: 100 })
      visits.items = page.items
      if (!page.items.length) {
        const waiting = await props.client.supplement.listVisits({ status: 'WAITING', size: 100 })
        visits.items = waiting.items
      }
    } else {
      visits.items = []
      visits.realModeHint = '真实模式请从就诊队列进入，或输入就诊标识定位。'
    }
  } catch (error) {
    visits.error = error.message || '待接诊列表加载失败'
  } finally {
    visits.loading = false
  }
}

async function loadItems() {
  items.loading = true
  items.error = ''
  try {
    const page = await props.client.listMedicalItems({
      keyword: items.keyword,
      status: 'ACTIVE',
      size: 100
    })
    items.items = page.items
  } catch (error) {
    items.error = error.message || '收费项目加载失败'
  } finally {
    items.loading = false
  }
}

async function openVisit(visitId) {
  if (!visitId) {
    return
  }
  active.visitId = visitId
  active.loading = true
  active.error = ''
  emrForm.error = ''
  try {
    active.visit = await props.client.getVisit(visitId)
    if (props.client.mock) {
      const [orders, documents] = await Promise.all([
        props.client.supplement.visitOrders(visitId),
        props.client.supplement.visitEmrDocuments(visitId)
      ])
      active.orders = orders
      active.documents = documents
      active.ordersAvailable = true
    } else {
      active.orders = []
      active.documents = []
      active.ordersAvailable = false
    }
    loadEmrForm()
    loadTemplates()
  } catch (error) {
    active.error = error.message || '就诊加载失败'
  } finally {
    active.loading = false
  }
}

async function lookupVisit() {
  if (!visits.lookupId.trim()) {
    visits.error = '请输入就诊标识'
    return
  }
  await openVisit(visits.lookupId.trim())
}

function loadEmrForm() {
  const document = currentDocument.value
  if (document) {
    emrForm.documentId = document.documentId
    emrForm.templateId = document.templateId || ''
    emrForm.chiefComplaint = document.chiefComplaint || ''
    emrForm.presentIllness = document.presentIllness || ''
    emrForm.diagnosis = document.diagnosis?.length
      ? document.diagnosis.map(item => ({ ...item }))
      : [{ icdCode: '', icdName: '', type: 'PRIMARY', certainty: 'CONFIRMED' }]
    emrForm.revision = document.revision || 0
    emrForm.mode = 'edit'
  } else {
    emrForm.documentId = ''
    emrForm.chiefComplaint = ''
    emrForm.presentIllness = ''
    emrForm.diagnosis = [{ icdCode: '', icdName: '', type: 'PRIMARY', certainty: 'CONFIRMED' }]
    emrForm.revision = 0
    emrForm.mode = 'create'
  }
  emrForm.error = ''
}

async function loadTemplates() {
  try {
    emrForm.templates = await props.client.emrTemplates({
      departmentId: active.visit?.departmentId || ''
    })
  } catch {
    emrForm.templates = []
  }
}

function applyTemplate() {
  const template = emrForm.templates.find(item => item.templateId === emrForm.templateId)
  if (!template) {
    return
  }
  emrForm.chiefComplaint = template.chiefComplaint
  emrForm.presentIllness = template.presentIllness
  emrForm.diagnosis = template.diagnosis?.length
    ? template.diagnosis.map(item => ({ ...item }))
    : emrForm.diagnosis
  emit('notify', `已套用模板「${template.name}」`)
}

async function saveEmr() {
  if (!active.visit) {
    return
  }
  emrForm.saving = true
  emrForm.error = ''
  try {
    const body = {
      visitId: active.visit.visitId,
      templateId: emrForm.templateId,
      chiefComplaint: emrForm.chiefComplaint,
      presentIllness: emrForm.presentIllness,
      diagnosis: emrForm.diagnosis.filter(item => item.icdName || item.icdCode),
      revision: emrForm.revision
    }
    const document = emrForm.documentId
      ? await props.client.updateEmrDocument(emrForm.documentId, body)
      : await props.client.createEmrDocument(body)
    active.documents = [document, ...active.documents.filter(item => item.documentId !== document.documentId)]
    loadEmrForm()
    emit('notify', '病历草稿已保存')
  } catch (error) {
    emrForm.error = error.message || '病历保存失败'
  } finally {
    emrForm.saving = false
  }
}

async function signEmr() {
  if (!currentDocument.value) {
    return
  }
  const confirmed =
    typeof window === 'undefined' ||
    window.confirm('签名后病历不可直接修改，需通过修订生成新版本。确认签名？')
  if (!confirmed) {
    return
  }
  emrForm.saving = true
  emrForm.error = ''
  try {
    const document = await props.client.signEmrDocument(currentDocument.value.documentId, {
      confirm: true,
      signatureMethod: 'PASSWORD'
    })
    active.documents = [document]
    loadEmrForm()
    emit('notify', '病历已签名')
  } catch (error) {
    emrForm.error = error.message || '病历签名失败'
  } finally {
    emrForm.saving = false
  }
}

async function amendEmr() {
  if (!currentDocument.value) {
    return
  }
  const reason =
    typeof window !== 'undefined' ? window.prompt('请输入修订原因', '补充现病史描述') : '补充'
  if (reason === null) {
    return
  }
  emrForm.saving = true
  emrForm.error = ''
  try {
    const document = await props.client.amendEmrDocument(currentDocument.value.documentId, {
      reason: reason || '修订',
      changes: {
        chiefComplaint: emrForm.chiefComplaint,
        presentIllness: emrForm.presentIllness,
        diagnosis: emrForm.diagnosis.filter(item => item.icdName || item.icdCode)
      }
    })
    active.documents = [document]
    loadEmrForm()
    emit('notify', '病历已修订并生成新版本')
  } catch (error) {
    emrForm.error = error.message || '病历修订失败'
  } finally {
    emrForm.saving = false
  }
}

function addDiagnosis() {
  emrForm.diagnosis.push({ icdCode: '', icdName: '', type: 'SECONDARY', certainty: 'CONFIRMED' })
}

function removeDiagnosis(index) {
  emrForm.diagnosis.splice(index, 1)
  if (!emrForm.diagnosis.length) {
    addDiagnosis()
  }
}

function openOrderForm() {
  orderForm.open = true
  orderForm.error = ''
  orderForm.lines = []
  orderForm.draft = {
    chargeItemId: '',
    orderType: 'LAB',
    quantity: 1,
    priority: 'ROUTINE',
    dosage: '',
    dosageUnit: '',
    frequency: '',
    route: '',
    days: '',
    clinicalNote: ''
  }
  loadItems()
}

function onItemChange() {
  const item = selectedItem.value
  if (!item) {
    return
  }
  const map = {
    LAB: 'LAB',
    EXAM: 'EXAM',
    TREATMENT: 'TREATMENT',
    DRUG: 'PRESCRIPTION',
    MATERIAL: 'PROCEDURE',
    REGISTRATION: 'PROCEDURE',
    OTHER: 'PROCEDURE'
  }
  orderForm.draft.orderType = map[item.category] || 'PROCEDURE'
  orderForm.draft.dosageUnit = item.unit || ''
}

function addOrderLine() {
  const item = selectedItem.value
  if (!item) {
    orderForm.error = '请选择收费项目'
    return
  }
  orderForm.lines.push({
    chargeItemId: item.itemId,
    itemName: item.itemName,
    spec: item.spec,
    unit: item.unit,
    orderType: orderForm.draft.orderType,
    quantity: Number(orderForm.draft.quantity) || 1,
    priority: orderForm.draft.priority,
    dosage: orderForm.draft.dosage,
    dosageUnit: orderForm.draft.dosageUnit,
    frequency: orderForm.draft.frequency,
    route: orderForm.draft.route,
    days: orderForm.draft.days,
    clinicalNote: orderForm.draft.clinicalNote
  })
  orderForm.error = ''
  orderForm.draft.chargeItemId = ''
  orderForm.draft.quantity = 1
  orderForm.draft.clinicalNote = ''
}

function removeOrderLine(index) {
  orderForm.lines.splice(index, 1)
}

async function submitOrders() {
  if (!active.visit) {
    return
  }
  if (!orderForm.lines.length) {
    orderForm.error = '请先加入至少一条医嘱'
    return
  }
  orderForm.loading = true
  orderForm.error = ''
  try {
    const result = await props.client.createOrders(active.visit.visitId, orderForm.lines)
    active.orders = [...result.created, ...active.orders]
    if (result.rejected.length) {
      orderForm.error = result.rejected.map(item => `第 ${item.index + 1} 条：${item.message}`).join('；')
      emit('notify', `部分医嘱被拒绝：${result.rejected.length} 条`)
    } else {
      orderForm.lines = []
      orderForm.open = false
      emit('notify', `已开立 ${result.created.length} 条医嘱`)
    }
  } catch (error) {
    orderForm.error = error.message || '医嘱提交失败'
  } finally {
    orderForm.loading = false
  }
}

async function orderAction(order, action) {
  try {
    let updated = order
    if (action === 'submit') {
      updated = await props.client.submitOrder(order.orderId)
      emit('notify', `医嘱已提交：${order.itemName}`)
    } else if (action === 'cancel') {
      const reason = typeof window !== 'undefined' ? window.prompt('作废原因', '患者拒绝') : ''
      if (reason === null) {
        return
      }
      updated = await props.client.cancelOrder(order.orderId, { reason: reason || '作废' })
      emit('notify', '医嘱已作废')
    } else if (action === 'execute') {
      updated = await props.client.executeOrder(order.orderId, { executionNote: '护士执行确认' })
      emit('notify', '医嘱已执行')
    } else if (action === 'stop') {
      const reason = typeof window !== 'undefined' ? window.prompt('停嘱原因', '病情变化') : ''
      if (reason === null) {
        return
      }
      updated = await props.client.stopOrder(order.orderId, { reason: reason || '停嘱' })
      emit('notify', '医嘱已停嘱')
    }
    active.orders = active.orders.map(item =>
      item.orderId === order.orderId ? { ...item, ...updated } : item
    )
    if (props.client.mock) {
      active.orders = await props.client.supplement.visitOrders(active.visit.visitId)
    }
  } catch (error) {
    emit('notify', error.message || '医嘱操作失败')
  }
}

function orderTypeLabel(value) {
  return ORDER_TYPES.find(item => item.value === value)?.label || value
}

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'emr' && focus.visitId) {
      openVisit(focus.visitId)
    }
  },
  { deep: true }
)

onMounted(async () => {
  await loadVisits()
  await loadItems()
  if (props.focus?.visitId) {
    openVisit(props.focus.visitId)
  } else if (visits.items.length) {
    openVisit(visits.items[0].visitId)
  }
  loadTemplates()
})
</script>

<template>
  <section class="cln-view">
    <div class="cln-split emr">
      <div class="cln-pane">
        <article class="cln-card">
          <header class="cln-card-head">
            <div>
              <h3>待处理就诊</h3>
              <p class="cln-muted">就诊中优先，其次候诊；也可按就诊标识精确定位。</p>
            </div>
            <button class="cln-btn tiny" type="button" @click="loadVisits">刷新</button>
          </header>
          <form class="cln-filter" @submit.prevent="lookupVisit">
            <label class="cln-field" style="flex: 1;">
              <span>就诊标识</span>
              <input v-model="visits.lookupId" type="text" placeholder="vis_xxx" />
            </label>
            <button class="cln-btn small" type="submit">定位</button>
          </form>
          <div v-if="visits.realModeHint" class="cln-alert info">{{ visits.realModeHint }}</div>
          <div v-if="visits.error" class="cln-alert danger">{{ visits.error }}</div>
          <div v-if="visits.loading" class="cln-empty">加载中…</div>
          <div v-else-if="!visits.items.length" class="cln-empty">暂无待处理就诊。</div>
          <ul v-else class="cln-visit-list">
            <li
              v-for="visit in visits.items"
              :key="visit.visitId"
              :class="{ active: active.visitId === visit.visitId }"
              @click="openVisit(visit.visitId)"
            >
              <div>
                <strong>{{ visit.patientName || visit.patientId }}</strong>
                <p class="cln-muted">{{ visit.departmentName }} · {{ visit.doctorName }}</p>
              </div>
              <StatusBadge :value="visit.status" kind="VISIT_STATUSES" />
            </li>
          </ul>
        </article>
      </div>

      <div class="cln-pane">
        <article class="cln-card">
          <header class="cln-card-head">
            <div>
              <h3>医嘱与门诊病历</h3>
              <p class="cln-muted">
                {{ active.visit ? `${active.visit.patientName} · ${active.visit.visitNo}` : '请选择左侧就诊' }}
              </p>
            </div>
            <div v-if="active.visit" class="cln-inline">
              <button v-if="canOrderWrite && active.visit.status === 'IN_PROGRESS'" class="cln-btn tiny primary" type="button" @click="openOrderForm">
                开医嘱
              </button>
              <button class="cln-btn tiny" type="button" @click="emit('navigate', 'visit', { visitId: active.visit.visitId })">
                就诊工作台
              </button>
            </div>
          </header>

          <div v-if="active.error" class="cln-alert danger">{{ active.error }}</div>
          <div v-if="active.loading" class="cln-empty">加载中…</div>
          <div v-else-if="!active.visit" class="cln-empty">选择就诊后在此开医嘱、写病历与签名。</div>
          <template v-else>
            <div v-if="!active.ordersAvailable" class="cln-alert info">
              真实模式下契约未提供就诊医嘱列表接口，本页仅展示本次会话新开医嘱；历史医嘱请由服务端补齐查询能力。
            </div>

            <h4 class="cln-sub-title">医嘱（{{ active.orders.length }}）</h4>
            <div v-if="!active.orders.length" class="cln-empty">暂无医嘱。</div>
            <table v-else class="cln-table">
              <thead>
                <tr>
                  <th>类型</th>
                  <th>项目</th>
                  <th class="num">数量</th>
                  <th class="num">金额</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="order in active.orders" :key="order.orderId">
                  <td>{{ orderTypeLabel(order.orderType) }}</td>
                  <td>
                    {{ order.itemName }}
                    <span v-if="order.dosage" class="cln-muted"> · {{ order.dosage }}{{ order.dosageUnit }} {{ order.frequency }}</span>
                  </td>
                  <td class="num">{{ order.quantity }} {{ order.unit }}</td>
                  <td class="num">{{ currency(order.amount) }}</td>
                  <td><StatusBadge :value="order.status" kind="ORDER_STATUSES" /></td>
                  <td>
                    <div class="cln-inline">
                      <button
                        v-for="action in ['submit', 'execute', 'stop', 'cancel']"
                        :key="action"
                        class="cln-btn tiny"
                        type="button"
                        :disabled="!orderActionState(order, { can: props.can })[action].allowed"
                        :title="orderActionState(order, { can: props.can })[action].reason"
                        @click="orderAction(order, action)"
                      >
                        {{ { submit: '提交', execute: '执行', stop: '停嘱', cancel: '作废' }[action] }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>

            <h4 class="cln-sub-title">门诊病历</h4>
            <div class="cln-inline" style="margin-bottom: 8px;">
              <StatusBadge v-if="currentDocument" :value="currentDocument.status" kind="EMR_STATUSES" />
              <span v-if="currentDocument" class="cln-muted">
                版本 {{ currentDocument.revision }} · 签名 {{ dateTimeText(currentDocument.signedAt) }}
              </span>
              <span v-else class="cln-muted">尚未创建病历</span>
            </div>

            <div class="cln-form grid-2">
              <label class="cln-field span-2">
                <span>病历模板</span>
                <div class="cln-inline">
                  <select v-model="emrForm.templateId" style="flex: 1;">
                    <option value="">不使用模板</option>
                    <option v-for="template in emrForm.templates" :key="template.templateId" :value="template.templateId">
                      {{ template.name }}
                    </option>
                  </select>
                  <button class="cln-btn tiny" type="button" @click="applyTemplate">套用</button>
                </div>
              </label>
              <label class="cln-field span-2">
                <span>主诉</span>
                <input v-model="emrForm.chiefComplaint" type="text" :disabled="!canEditEmr" />
              </label>
              <label class="cln-field span-2">
                <span>现病史</span>
                <textarea v-model="emrForm.presentIllness" rows="4" :disabled="!canEditEmr"></textarea>
              </label>
            </div>

            <div class="cln-diagnosis">
              <div class="cln-inline" style="justify-content: space-between;">
                <strong>诊断</strong>
                <button v-if="canEditEmr" class="cln-btn tiny" type="button" @click="addDiagnosis">添加诊断</button>
              </div>
              <div v-for="(row, index) in emrForm.diagnosis" :key="index" class="cln-diagnosis-row">
                <input v-model="row.icdCode" type="text" placeholder="ICD 编码" :disabled="!canEditEmr" />
                <input v-model="row.icdName" type="text" placeholder="诊断名称" :disabled="!canEditEmr" />
                <select v-model="row.type" :disabled="!canEditEmr">
                  <option v-for="item in DIAGNOSIS_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
                <select v-model="row.certainty" :disabled="!canEditEmr">
                  <option v-for="item in DIAGNOSIS_CERTAINTY" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
                <button v-if="canEditEmr" class="cln-btn tiny" type="button" @click="removeDiagnosis(index)">删除</button>
              </div>
            </div>

            <div v-if="emrForm.error" class="cln-alert danger">{{ emrForm.error }}</div>
            <div class="cln-form-actions">
              <button v-if="canEditEmr" class="cln-btn small" type="button" :disabled="emrForm.saving" @click="saveEmr">
                {{ emrForm.saving ? '保存中…' : '保存草稿' }}
              </button>
              <button
                v-if="canEmrSign && emrState.sign.allowed"
                class="cln-btn small primary"
                type="button"
                :disabled="emrForm.saving"
                @click="signEmr"
              >
                病历签名
              </button>
              <button
                v-if="canEmrWrite && emrState.amend.allowed"
                class="cln-btn small"
                type="button"
                :disabled="emrForm.saving"
                @click="amendEmr"
              >
                修订病历
              </button>
              <span v-if="currentDocument && !emrState.edit.allowed" class="cln-muted">
                病历已签名，只读；如需修改请使用「修订病历」生成新版本。
              </span>
            </div>

            <div v-if="currentDocument?.history?.length" class="cln-history">
              <strong>历史版本</strong>
              <ul>
                <li v-for="row in currentDocument.history" :key="row.revision">
                  v{{ row.revision }} · {{ row.reason }} · {{ dateTimeText(row.signedAt) }}
                </li>
              </ul>
            </div>
          </template>
        </article>
      </div>
    </div>

    <div v-if="orderForm.open" class="cln-modal-mask" @click.self="orderForm.open = false">
      <div class="cln-modal wide" role="dialog" aria-label="开医嘱">
        <header class="cln-modal-head">
          <h3>开医嘱</h3>
          <button class="cln-btn tiny" type="button" @click="orderForm.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <div class="cln-form grid-2">
            <label class="cln-field span-2">
              <span>收费项目</span>
              <div class="cln-inline">
                <input v-model="items.keyword" type="search" placeholder="项目名称 / 编码" style="flex: 1;" @keyup.enter="loadItems" />
                <button class="cln-btn tiny" type="button" @click="loadItems">检索</button>
              </div>
            </label>
            <label class="cln-field span-2">
              <span>选择项目</span>
              <select v-model="orderForm.draft.chargeItemId" @change="onItemChange">
                <option value="">请选择</option>
                <option v-for="item in items.items" :key="item.itemId" :value="item.itemId">
                  {{ item.itemCode }} · {{ item.itemName }} · {{ currency(item.currentPrice) }}
                </option>
              </select>
            </label>
            <label class="cln-field">
              <span>医嘱类型</span>
              <select v-model="orderForm.draft.orderType">
                <option v-for="item in ORDER_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="cln-field">
              <span>数量</span>
              <input v-model.number="orderForm.draft.quantity" type="number" min="0.01" step="0.01" />
            </label>
            <label class="cln-field">
              <span>优先级</span>
              <select v-model="orderForm.draft.priority">
                <option v-for="item in ORDER_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="cln-field">
              <span>单次剂量</span>
              <input v-model="orderForm.draft.dosage" type="number" step="0.01" />
            </label>
            <label class="cln-field">
              <span>剂量单位</span>
              <input v-model="orderForm.draft.dosageUnit" type="text" />
            </label>
            <label class="cln-field">
              <span>频次</span>
              <input v-model="orderForm.draft.frequency" type="text" placeholder="每日三次" />
            </label>
            <label class="cln-field">
              <span>给药途径</span>
              <input v-model="orderForm.draft.route" type="text" placeholder="口服" />
            </label>
            <label class="cln-field">
              <span>天数</span>
              <input v-model.number="orderForm.draft.days" type="number" min="1" />
            </label>
            <label class="cln-field span-2">
              <span>临床备注</span>
              <input v-model="orderForm.draft.clinicalNote" type="text" />
            </label>
          </div>
          <div class="cln-inline">
            <button class="cln-btn small" type="button" @click="addOrderLine">加入医嘱</button>
            <span v-if="selectedItem" class="cln-muted">
              已选 {{ selectedItem.itemName }} · {{ MEDICAL_ITEM_CATEGORIES.find(c => c.value === selectedItem.category)?.label }}
            </span>
          </div>

          <div v-if="orderForm.error" class="cln-alert danger" style="margin-top: 10px;">{{ orderForm.error }}</div>

          <h4 class="cln-sub-title">待提交医嘱（{{ orderForm.lines.length }}）</h4>
          <div v-if="!orderForm.lines.length" class="cln-empty">尚未加入医嘱。</div>
          <table v-else class="cln-table">
            <thead>
              <tr><th>项目</th><th>类型</th><th class="num">数量</th><th>频次</th><th>操作</th></tr>
            </thead>
            <tbody>
              <tr v-for="(line, index) in orderForm.lines" :key="index">
                <td>{{ line.itemName }}</td>
                <td>{{ orderTypeLabel(line.orderType) }}</td>
                <td class="num">{{ line.quantity }} {{ line.unit }}</td>
                <td>{{ line.frequency || '—' }}</td>
                <td><button class="cln-btn tiny" type="button" @click="removeOrderLine(index)">移除</button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="orderForm.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="orderForm.loading" @click="submitOrders">
            {{ orderForm.loading ? '提交中…' : '批量提交医嘱' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
