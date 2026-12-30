<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { CLN_PERMISSIONS, registrationActionState } from '../permissions'
import {
  REG_CHANNELS,
  REG_TYPES,
  SLOT_PERIODS,
  SLOT_STATUSES,
  REGISTRATION_STATUSES
} from '../constants'
import { addDays, currency, dateText, today, weekdayText } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  org: { type: Object, required: true },
  focus: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['navigate', 'notify', 'refresh-org'])

const canScheduleWrite = computed(() => props.can(CLN_PERMISSIONS.SCHEDULE_WRITE))
const canRegWrite = computed(() => props.can(CLN_PERMISSIONS.REGISTRATION_WRITE))

const view = ref('slots')

const slots = reactive({
  items: [],
  loading: false,
  error: '',
  filters: {
    campusId: 'ALL',
    departmentId: 'ALL',
    slotDate: today(),
    status: 'ALL'
  }
})

const slotForm = reactive({
  open: false,
  campusId: '',
  departmentId: '',
  doctorId: '',
  doctorName: '',
  slotDate: today(),
  period: 'AM',
  regType: 'NORMAL',
  feeAmount: 15,
  capacity: 20,
  submitting: false,
  error: ''
})

const desk = reactive({
  keyword: '',
  patients: [],
  patient: null,
  patientLoading: false,
  patientError: '',
  slotDate: today(),
  departmentId: 'ALL',
  selectedSlot: null,
  channel: 'WINDOW',
  regType: 'NORMAL',
  remark: '',
  submitting: false,
  error: '',
  receipt: null,
  checkIn: null
})

const records = reactive({
  items: [],
  loading: false,
  error: '',
  visitDate: today(),
  status: 'ALL',
  lookupId: '',
  realModeHint: ''
})

const cancelDialog = reactive({
  open: false,
  registration: null,
  reason: '',
  refundFee: true,
  submitting: false,
  error: ''
})

const reassignDialog = reactive({
  open: false,
  registration: null,
  slots: [],
  targetSlotId: '',
  reason: '',
  submitting: false,
  loading: false,
  error: ''
})

const campusOptions = computed(() => props.org.campuses || [])
const departmentOptions = computed(() => {
  const campusId = slots.filters.campusId
  return (props.org.departments || []).filter(
    item => campusId === 'ALL' || !item.campusId || item.campusId === campusId
  )
})

// 号源表单按所选院区联动科室，取值只能来自组织字典，避免手填 D001 这类裸标识
const slotDepartmentOptions = computed(() =>
  (props.org.departments || []).filter(
    item => !slotForm.campusId || !item.campusId || item.campusId === slotForm.campusId
  )
)

function changeSlotCampus() {
  if (!slotDepartmentOptions.value.some(item => item.id === slotForm.departmentId)) {
    slotForm.departmentId = slotDepartmentOptions.value[0]?.id || ''
  }
}

const deskSlots = computed(() =>
  slots.items.filter(
    slot =>
      slot.slotDate === desk.slotDate &&
      slot.status === 'PUBLISHED' &&
      slot.available > 0 &&
      (desk.departmentId === 'ALL' || slot.departmentId === desk.departmentId)
  )
)

const receiptActions = computed(() =>
  desk.receipt
    ? registrationActionState(desk.receipt, { can: props.can })
    : null
)

async function loadSlots() {
  slots.loading = true
  slots.error = ''
  try {
    const page = await props.client.listSlots({
      campusId: slots.filters.campusId,
      departmentId: slots.filters.departmentId,
      slotDate: slots.filters.slotDate,
      status: slots.filters.status,
      size: 100
    })
    slots.items = page.items
  } catch (error) {
    slots.error = error.message || '号源加载失败'
  } finally {
    slots.loading = false
  }
}

function openSlotForm() {
  slotForm.open = true
  slotForm.campusId = campusOptions.value[0]?.id || ''
  slotForm.departmentId = slotDepartmentOptions.value[0]?.id || ''
  slotForm.doctorId = props.org.doctors[0]?.id || ''
  slotForm.doctorName = props.org.doctors[0]?.name || ''
  slotForm.slotDate = today()
  slotForm.period = 'AM'
  slotForm.regType = 'NORMAL'
  slotForm.feeAmount = 15
  slotForm.capacity = 20
  slotForm.error = ''
}

async function submitSlot() {
  if (!slotForm.campusId || !slotForm.departmentId || !slotForm.doctorId) {
    slotForm.error = '院区、科室与医生为必填项'
    return
  }
  if (!slotForm.doctorName.trim()) {
    slotForm.error = '医生姓名为必填项'
    return
  }
  slotForm.submitting = true
  slotForm.error = ''
  try {
    const result = await props.client.createSlots({ ...slotForm })
    const name = result?.doctorName || slotForm.doctorName
    emit('notify', `号源已生成：${name} ${result?.slotDate || slotForm.slotDate} ${result?.period || slotForm.period}`)
    slotForm.open = false
    slots.filters.slotDate = slotForm.slotDate
    await loadSlots()
    emit('refresh-org')
  } catch (error) {
    slotForm.error = error.message || '号源生成失败'
  } finally {
    slotForm.submitting = false
  }
}

async function publishSlot(slot) {
  try {
    await props.client.publishSlots([slot.slotId])
    emit('notify', `号源已发布：${slot.doctorName} ${slot.slotDate} ${slot.period}`)
    await loadSlots()
  } catch (error) {
    emit('notify', error.message || '发布失败')
  }
}

async function closeSlot(slot) {
  const reason = typeof window !== 'undefined' ? window.prompt('请输入停诊原因', '医生临时停诊') : ''
  if (reason === null) {
    return
  }
  try {
    await props.client.closeSlot(slot.slotId, { reason: reason || '停诊' })
    emit('notify', '号源已停诊')
    await loadSlots()
  } catch (error) {
    emit('notify', error.message || '停诊失败')
  }
}

async function searchPatients() {
  if (!desk.keyword.trim()) {
    return
  }
  desk.patientLoading = true
  desk.patientError = ''
  try {
    const page = await props.client.listPatients({ keyword: desk.keyword, size: 8 })
    desk.patients = page.items
    if (!page.items.length) {
      desk.patientError = '未找到患者，请先在「患者主索引」建档'
    }
  } catch (error) {
    desk.patientError = error.message || '患者检索失败'
  } finally {
    desk.patientLoading = false
  }
}

function selectPatient(patient) {
  desk.patient = patient
  desk.patients = []
  desk.checkIn = null
  desk.receipt = null
  desk.patientError = ''
}

async function loadPatientById(patientId) {
  if (!patientId) {
    return
  }
  try {
    desk.patient = await props.client.getPatient(patientId)
    desk.keyword = desk.patient.patientNo
  } catch (error) {
    desk.patientError = error.message || '患者加载失败'
  }
}

function selectSlot(slot) {
  desk.selectedSlot = slot
  desk.regType = slot.regType
  desk.error = ''
}

async function submitRegistration() {
  if (!desk.patient) {
    desk.error = '请先选择患者'
    return
  }
  if (!desk.selectedSlot) {
    desk.error = '请选择号源'
    return
  }
  desk.submitting = true
  desk.error = ''
  try {
    const registration = await props.client.createRegistration({
      patientId: desk.patient.patientId,
      slotId: desk.selectedSlot.slotId,
      regType: desk.regType,
      channel: desk.channel,
      insuranceType: desk.patient.insuranceType,
      remark: desk.remark
    })
    desk.receipt = registration
    desk.checkIn = null
    emit('notify', `挂号成功：${registration.registrationNo}，排队号 ${registration.queueNo}`)
    await loadSlots()
    await loadRecords()
  } catch (error) {
    desk.error = error.message || '挂号失败'
  } finally {
    desk.submitting = false
  }
}

async function checkIn() {
  if (!desk.receipt) {
    return
  }
  try {
    const result = await props.client.checkInRegistration(desk.receipt.registrationId)
    desk.checkIn = result
    desk.receipt = await props.client.getRegistration(desk.receipt.registrationId)
    emit('notify', `签到成功：排队号 ${result.queueNo}，前方 ${result.waitingAhead} 人`)
    await loadRecords()
  } catch (error) {
    emit('notify', error.message || '签到失败')
  }
}

function openCancel(registration) {
  cancelDialog.open = true
  cancelDialog.registration = registration
  cancelDialog.reason = ''
  cancelDialog.refundFee = true
  cancelDialog.error = ''
}

async function submitCancel() {
  if (!cancelDialog.reason.trim()) {
    cancelDialog.error = '请填写退号原因'
    return
  }
  cancelDialog.submitting = true
  cancelDialog.error = ''
  try {
    await props.client.cancelRegistration(cancelDialog.registration.registrationId, {
      reason: cancelDialog.reason,
      refundFee: cancelDialog.refundFee
    })
    emit('notify', '退号完成，号源已释放')
    cancelDialog.open = false
    desk.receipt = null
    desk.checkIn = null
    await loadSlots()
    await loadRecords()
  } catch (error) {
    cancelDialog.error = error.message || '退号失败'
  } finally {
    cancelDialog.submitting = false
  }
}

async function openReassign(registration) {
  reassignDialog.open = true
  reassignDialog.registration = registration
  reassignDialog.targetSlotId = ''
  reassignDialog.reason = ''
  reassignDialog.error = ''
  reassignDialog.loading = true
  try {
    const page = await props.client.listSlots({
      slotDate: registration.visitDate,
      status: 'PUBLISHED',
      size: 100
    })
    reassignDialog.slots = page.items.filter(slot => slot.available > 0)
  } catch (error) {
    reassignDialog.error = error.message || '可用号源加载失败'
  } finally {
    reassignDialog.loading = false
  }
}

async function submitReassign() {
  if (!reassignDialog.targetSlotId) {
    reassignDialog.error = '请选择目标号源'
    return
  }
  reassignDialog.submitting = true
  reassignDialog.error = ''
  try {
    await props.client.reassignRegistration(reassignDialog.registration.registrationId, {
      targetSlotId: reassignDialog.targetSlotId,
      reason: reassignDialog.reason
    })
    emit('notify', '改约完成')
    reassignDialog.open = false
    desk.receipt = null
    await loadSlots()
    await loadRecords()
  } catch (error) {
    reassignDialog.error = error.message || '改约失败'
  } finally {
    reassignDialog.submitting = false
  }
}

async function loadRecords() {
  records.error = ''
  records.realModeHint = ''
  records.loading = true
  try {
    const page = await props.client.supplement.listRegistrations({
      patientId: '',
      visitDate: records.visitDate,
      status: records.status === 'ALL' ? '' : records.status,
      size: 100
    })
    records.items = page.items
  } catch (error) {
    records.error = error.message || '挂号记录加载失败'
  } finally {
    records.loading = false
  }
}

async function lookupRegistration() {
  if (!records.lookupId.trim()) {
    records.error = '请输入挂号单标识'
    return
  }
  records.loading = true
  records.error = ''
  try {
    const registration = await props.client.getRegistration(records.lookupId.trim())
    records.items = [registration]
  } catch (error) {
    records.items = []
    records.error = error.message || '挂号单查询失败'
  } finally {
    records.loading = false
  }
}

function goCharge(registration) {
  if (registration?.chargeId) {
    emit('navigate', 'charge', { chargeId: registration.chargeId })
  } else {
    emit('navigate', 'charge')
  }
}

watch(view, key => {
  if (key === 'desk') {
    loadSlots()
  }
  if (key === 'records') {
    loadRecords()
  }
})

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'registration' && focus.patientId) {
      view.value = 'desk'
      loadPatientById(focus.patientId)
    }
  },
  { deep: true }
)

onMounted(() => {
  loadSlots()
  if (props.focus?.patientId) {
    view.value = 'desk'
    loadPatientById(props.focus.patientId)
  }
})
</script>

<template>
  <section class="cln-view">
    <div class="cln-subnav">
      <button type="button" :class="{ active: view === 'slots' }" @click="view = 'slots'">号源看板</button>
      <button type="button" :class="{ active: view === 'desk' }" @click="view = 'desk'">挂号台</button>
      <button type="button" :class="{ active: view === 'records' }" @click="view = 'records'">挂号记录</button>
    </div>

    <template v-if="view === 'slots'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>号源看板</h3>
            <p class="cln-muted">按院区、科室与日期查看余量；院区与科室均来自号源数据，不在页面写死。</p>
          </div>
          <button v-if="canScheduleWrite" class="cln-btn small primary" type="button" @click="openSlotForm">
            批量生成号源
          </button>
        </header>
        <form class="cln-filter" @submit.prevent="loadSlots">
          <label class="cln-field">
            <span>院区</span>
            <select v-model="slots.filters.campusId" aria-label="号源院区">
              <option value="ALL">全部院区</option>
              <option v-for="item in campusOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>科室</span>
            <select v-model="slots.filters.departmentId" aria-label="号源科室">
              <option value="ALL">全部科室</option>
              <option v-for="item in departmentOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>日期</span>
            <input v-model="slots.filters.slotDate" type="date" aria-label="号源日期" />
          </label>
          <label class="cln-field">
            <span>状态</span>
            <select v-model="slots.filters.status" aria-label="号源状态">
              <option value="ALL">全部</option>
              <option v-for="item in SLOT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <button class="cln-btn small primary" type="submit">查询</button>
          <button class="cln-btn small" type="button" @click="slots.filters.slotDate = addDays(today(), 1); loadSlots()">明日</button>
        </form>

        <div v-if="slots.error" class="cln-alert danger">{{ slots.error }}</div>
        <div v-if="slots.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!slots.items.length" class="cln-empty">
          {{ slots.filters.slotDate }} 暂无号源。可切换日期，或由号源管理员批量生成并发布。
        </div>
        <div v-else class="cln-slot-grid">
          <article v-for="slot in slots.items" :key="slot.slotId" class="cln-slot" :class="{ closed: slot.status === 'CLOSED' }">
            <header>
              <strong>{{ slot.doctorName }}</strong>
              <StatusBadge :value="slot.status" kind="SLOT_STATUSES" />
            </header>
            <p class="cln-muted">
              {{ slot.departmentName }} · {{ slot.campusName }} · {{ SLOT_PERIODS.find(p => p.value === slot.period)?.label }}
              · {{ slot.startTime }}–{{ slot.endTime }}
            </p>
            <div class="cln-slot-meta">
              <span>{{ REG_TYPES.find(t => t.value === slot.regType)?.label }}</span>
              <span>{{ currency(slot.feeAmount) }}</span>
              <span :class="{ 'cln-danger-text': slot.available === 0 }">
                余 {{ slot.available }} / {{ slot.capacity }}
              </span>
            </div>
            <div class="cln-slot-bar">
              <span :style="{ width: `${slot.capacity ? Math.min(100, (slot.available / slot.capacity) * 100) : 0}%` }"></span>
            </div>
            <div class="cln-inline">
              <button
                v-if="canScheduleWrite && slot.status === 'DRAFT'"
                class="cln-btn tiny primary"
                type="button"
                @click="publishSlot(slot)"
              >
                发布
              </button>
              <button
                v-if="canScheduleWrite && slot.status === 'PUBLISHED'"
                class="cln-btn tiny"
                type="button"
                @click="closeSlot(slot)"
              >
                停诊
              </button>
              <button
                v-if="slot.status === 'PUBLISHED' && slot.available > 0"
                class="cln-btn tiny"
                type="button"
                @click="desk.selectedSlot = slot; desk.slotDate = slot.slotDate; view = 'desk'"
              >
                去挂号
              </button>
            </div>
          </article>
        </div>
      </article>
    </template>

    <template v-else-if="view === 'desk'">
      <div class="cln-split">
        <div class="cln-pane">
          <article class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>① 选择患者</h3>
                <p class="cln-muted">按姓名、患者号或手机号检索；无记录时先建档。</p>
              </div>
            </header>
            <form class="cln-filter" @submit.prevent="searchPatients">
              <label class="cln-field" style="flex: 1;">
                <span>患者关键字</span>
                <input v-model="desk.keyword" type="search" placeholder="姓名 / 患者号 / 手机号" aria-label="挂号患者关键字" />
              </label>
              <button class="cln-btn small primary" type="submit">检索</button>
            </form>
            <div v-if="desk.patientError" class="cln-alert danger">{{ desk.patientError }}</div>
            <div v-if="desk.patientLoading" class="cln-empty">检索中…</div>
            <ul v-else-if="desk.patients.length" class="cln-candidate-list selectable">
              <li v-for="patient in desk.patients" :key="patient.patientId">
                <button class="cln-link-btn" type="button" @click="selectPatient(patient)">
                  <strong>{{ patient.patientNo }} · {{ patient.name }}</strong>
                  <small class="cln-muted">{{ patient.idNoMasked || '无证件号' }} · {{ patient.phoneMasked }}</small>
                </button>
              </li>
            </ul>
            <div v-else-if="desk.patient" class="cln-selected-patient">
              <div>
                <strong>{{ desk.patient.name }}</strong>
                <p class="cln-muted">{{ desk.patient.patientNo }} · {{ desk.patient.phoneMasked || '无手机号' }}</p>
              </div>
              <button class="cln-btn tiny" type="button" @click="desk.patient = null; desk.keyword = ''">更换</button>
            </div>
          </article>

          <article class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>② 选择号源</h3>
                <p class="cln-muted">仅展示已发布且有余量的号源。</p>
              </div>
              <label class="cln-field" style="min-width: 150px;">
                <span>日期</span>
                <input v-model="desk.slotDate" type="date" @change="loadSlots" />
              </label>
            </header>
            <div class="cln-inline" style="margin-bottom: 10px;">
              <button
                v-for="dept in props.org.departments"
                :key="dept.id"
                class="cln-chip"
                :class="{ active: desk.departmentId === dept.id }"
                type="button"
                @click="desk.departmentId = desk.departmentId === dept.id ? 'ALL' : dept.id"
              >
                {{ dept.name }}
              </button>
              <button
                class="cln-chip"
                :class="{ active: desk.departmentId === 'ALL' }"
                type="button"
                @click="desk.departmentId = 'ALL'"
              >
                全部科室
              </button>
            </div>
            <div v-if="!deskSlots.length" class="cln-empty">该日期没有可约号源。</div>
            <div v-else class="cln-slot-grid compact">
              <button
                v-for="slot in deskSlots"
                :key="slot.slotId"
                class="cln-slot selectable"
                :class="{ selected: desk.selectedSlot?.slotId === slot.slotId }"
                type="button"
                @click="selectSlot(slot)"
              >
                <strong>{{ slot.doctorName }}</strong>
                <span class="cln-muted">{{ slot.departmentName }} · {{ SLOT_PERIODS.find(p => p.value === slot.period)?.label }}</span>
                <span class="cln-slot-meta">
                  {{ REG_TYPES.find(t => t.value === slot.regType)?.label }} · {{ currency(slot.feeAmount) }}
                </span>
                <span class="cln-muted">余 {{ slot.available }} / {{ slot.capacity }}</span>
              </button>
            </div>
          </article>
        </div>

        <div class="cln-pane">
          <article class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>③ 确认挂号</h3>
                <p class="cln-muted">挂号费在「医疗收费」完成支付后签到。</p>
              </div>
            </header>
            <dl class="cln-detail-grid">
              <div><dt>患者</dt><dd>{{ desk.patient ? `${desk.patient.patientNo} ${desk.patient.name}` : '未选择' }}</dd></div>
              <div><dt>号源</dt><dd>{{ desk.selectedSlot ? `${desk.selectedSlot.departmentName} ${desk.selectedSlot.doctorName}` : '未选择' }}</dd></div>
              <div><dt>就诊日期</dt><dd>{{ desk.selectedSlot?.slotDate ? `${dateText(desk.selectedSlot.slotDate)} ${weekdayText(desk.selectedSlot.slotDate)}` : '—' }}</dd></div>
              <div><dt>挂号费</dt><dd>{{ desk.selectedSlot ? currency(desk.selectedSlot.feeAmount) : '—' }}</dd></div>
            </dl>
            <div class="cln-form grid-2">
              <label class="cln-field">
                <span>挂号类型</span>
                <select v-model="desk.regType">
                  <option v-for="item in REG_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
              </label>
              <label class="cln-field">
                <span>挂号渠道</span>
                <select v-model="desk.channel">
                  <option v-for="item in REG_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
              </label>
              <label class="cln-field span-2">
                <span>备注</span>
                <input v-model="desk.remark" type="text" maxlength="200" />
              </label>
            </div>
            <div v-if="desk.error" class="cln-alert danger">{{ desk.error }}</div>
            <div class="cln-form-actions">
              <button class="cln-btn small primary" type="button" :disabled="desk.submitting" @click="submitRegistration">
                {{ desk.submitting ? '挂号中…' : '确认挂号' }}
              </button>
            </div>

            <div v-if="desk.receipt" class="cln-receipt">
              <header>
                <span>挂号凭条</span>
                <StatusBadge :value="desk.receipt.status" kind="REGISTRATION_STATUSES" />
              </header>
              <strong class="cln-receipt-no">{{ desk.receipt.registrationNo }}</strong>
              <dl class="cln-detail-grid">
                <div><dt>科室 / 医生</dt><dd>{{ desk.receipt.departmentName }} / {{ desk.receipt.doctorName }}</dd></div>
                <div><dt>就诊时段</dt><dd>{{ dateText(desk.receipt.visitDate) }} {{ desk.receipt.period }}</dd></div>
                <div><dt>排队号</dt><dd class="cln-queue-no">{{ desk.receipt.queueNo }}</dd></div>
                <div><dt>挂号费</dt><dd>{{ currency(desk.receipt.feeAmount) }}</dd></div>
                <div><dt>收费状态</dt><dd><StatusBadge :value="desk.receipt.paymentStatus" kind="PAYMENT_STATUSES" /></dd></div>
                <div><dt>收费单</dt><dd class="mono">{{ desk.receipt.chargeId || '—' }}</dd></div>
              </dl>
              <div class="cln-inline wrap">
                <button class="cln-btn tiny primary" type="button" @click="goCharge(desk.receipt)">去收费</button>
                <button
                  v-if="receiptActions?.checkIn.visible"
                  class="cln-btn tiny"
                  type="button"
                  :disabled="!receiptActions.checkIn.allowed"
                  :title="receiptActions.checkIn.reason"
                  @click="checkIn"
                >
                  签到
                </button>
                <button
                  v-if="receiptActions?.cancel.visible"
                  class="cln-btn tiny"
                  type="button"
                  :disabled="!receiptActions.cancel.allowed"
                  :title="receiptActions.cancel.reason"
                  @click="openCancel(desk.receipt)"
                >
                  退号
                </button>
                <button
                  v-if="receiptActions?.reassign.visible"
                  class="cln-btn tiny"
                  type="button"
                  :disabled="!receiptActions.reassign.allowed"
                  :title="receiptActions.reassign.reason"
                  @click="openReassign(desk.receipt)"
                >
                  改约
                </button>
              </div>
              <div v-if="desk.checkIn" class="cln-alert info">
                已签到：{{ desk.checkIn.visitNo }}，排队号 {{ desk.checkIn.queueNo }}，前方
                {{ desk.checkIn.waitingAhead }} 人
              </div>
            </div>
          </article>
        </div>
      </div>
    </template>

    <template v-else>
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>挂号记录</h3>
            <p class="cln-muted">
              演示模式展示当日挂号；真实模式按就诊日期与状态加载挂号列表，也可按挂号单标识精确查询。
            </p>
          </div>
          <div class="cln-inline">
            <input v-model="records.lookupId" class="cln-input-inline" type="text" placeholder="挂号单标识" />
            <button class="cln-btn small" type="button" @click="lookupRegistration">按标识查询</button>
          </div>
        </header>
        <form class="cln-filter" @submit.prevent="loadRecords">
          <label class="cln-field">
            <span>就诊日期</span>
            <input v-model="records.visitDate" type="date" @change="loadRecords" />
          </label>
          <label class="cln-field">
            <span>状态</span>
            <select v-model="records.status" @change="loadRecords">
              <option value="ALL">全部</option>
              <option v-for="item in REGISTRATION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <button class="cln-btn small" type="submit">刷新</button>
        </form>
        <div v-if="records.realModeHint" class="cln-alert info">{{ records.realModeHint }}</div>
        <div v-if="records.error" class="cln-alert danger">{{ records.error }}</div>
        <div v-if="records.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!records.items.length" class="cln-empty">暂无挂号记录。</div>
        <table v-else class="cln-table">
          <thead>
            <tr>
              <th>挂号单</th>
              <th>患者</th>
              <th>科室 / 医生</th>
              <th>排队号</th>
              <th>费用</th>
              <th>挂号状态</th>
              <th>收费</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="registration in records.items" :key="registration.registrationId">
              <td class="mono">{{ registration.registrationNo }}</td>
              <td>{{ registration.patientName || registration.patientId }}</td>
              <td>{{ registration.departmentName }} / {{ registration.doctorName }}</td>
              <td class="cln-queue-no">{{ registration.queueNo }}</td>
              <td>{{ currency(registration.feeAmount) }}</td>
              <td><StatusBadge :value="registration.status" kind="REGISTRATION_STATUSES" /></td>
              <td><StatusBadge :value="registration.paymentStatus" kind="PAYMENT_STATUSES" /></td>
              <td>
                <div class="cln-inline">
                  <button
                    class="cln-btn tiny"
                    type="button"
                    @click="desk.receipt = registration; desk.patient = null; view = 'desk'"
                  >
                    查看
                  </button>
                  <button
                    class="cln-btn tiny"
                    type="button"
                    :disabled="!registrationActionState(registration, { can: props.can }).cancel.allowed"
                    @click="openCancel(registration)"
                  >
                    退号
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </article>
    </template>

    <div v-if="slotForm.open" class="cln-modal-mask" @click.self="slotForm.open = false">
      <div class="cln-modal" role="dialog" aria-label="生成号源">
        <header class="cln-modal-head">
          <h3>批量生成号源</h3>
          <button class="cln-btn tiny" type="button" @click="slotForm.open = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field">
            <span>院区 *</span>
            <select v-model="slotForm.campusId" @change="changeSlotCampus">
              <option value="">请选择院区</option>
              <option v-for="item in campusOptions" :key="item.id" :value="item.id">
                {{ item.name || item.id }}
              </option>
            </select>
          </label>
          <label class="cln-field">
            <span>科室 *</span>
            <select v-model="slotForm.departmentId">
              <option value="">请选择科室</option>
              <option v-for="item in slotDepartmentOptions" :key="item.id" :value="item.id">
                {{ item.name || item.id }}
              </option>
            </select>
          </label>
          <label class="cln-field">
            <span>医生 *</span>
            <input v-model="slotForm.doctorId" list="cln-doctor-options" placeholder="选择或输入医生标识" />
            <datalist id="cln-doctor-options">
              <option v-for="doctor in props.org.doctors" :key="doctor.id" :value="doctor.id">{{ doctor.name }}</option>
            </datalist>
          </label>
          <label class="cln-field">
            <span>医生姓名 *</span>
            <input v-model="slotForm.doctorName" placeholder="如 张明" />
          </label>
          <label class="cln-field">
            <span>日期 *</span>
            <input v-model="slotForm.slotDate" type="date" />
          </label>
          <label class="cln-field">
            <span>时段 *</span>
            <select v-model="slotForm.period">
              <option v-for="item in SLOT_PERIODS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>挂号类型 *</span>
            <select v-model="slotForm.regType">
              <option v-for="item in REG_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>挂号费</span>
            <input v-model.number="slotForm.feeAmount" type="number" min="0" step="0.01" />
          </label>
          <label class="cln-field">
            <span>号源数</span>
            <input v-model.number="slotForm.capacity" type="number" min="1" max="200" />
          </label>
          <div v-if="slotForm.error" class="cln-alert danger span-2">{{ slotForm.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="slotForm.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="slotForm.submitting" @click="submitSlot">
            {{ slotForm.submitting ? '生成中…' : '生成号源' }}
          </button>
        </footer>
      </div>
    </div>

    <div v-if="cancelDialog.open" class="cln-modal-mask" @click.self="cancelDialog.open = false">
      <div class="cln-modal" role="dialog" aria-label="退号">
        <header class="cln-modal-head">
          <h3>退号</h3>
          <button class="cln-btn tiny" type="button" @click="cancelDialog.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <p class="cln-muted">{{ cancelDialog.registration?.registrationNo }} · {{ cancelDialog.registration?.patientName }}</p>
          <label class="cln-field">
            <span>退号原因 *</span>
            <input v-model="cancelDialog.reason" type="text" maxlength="200" />
          </label>
          <label class="cln-check">
            <input v-model="cancelDialog.refundFee" type="checkbox" />
            同步退还挂号费
          </label>
          <div v-if="cancelDialog.error" class="cln-alert danger">{{ cancelDialog.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="cancelDialog.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="cancelDialog.submitting" @click="submitCancel">确认退号</button>
        </footer>
      </div>
    </div>

    <div v-if="reassignDialog.open" class="cln-modal-mask" @click.self="reassignDialog.open = false">
      <div class="cln-modal" role="dialog" aria-label="改约">
        <header class="cln-modal-head">
          <h3>改约</h3>
          <button class="cln-btn tiny" type="button" @click="reassignDialog.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <p class="cln-muted">{{ reassignDialog.registration?.registrationNo }} · 当前 {{ reassignDialog.registration?.departmentName }} {{ reassignDialog.registration?.doctorName }}</p>
          <div v-if="reassignDialog.loading" class="cln-empty">可用号源加载中…</div>
          <div v-else-if="!reassignDialog.slots.length" class="cln-empty">当日没有可改约号源。</div>
          <ul v-else class="cln-candidate-list selectable">
            <li v-for="slot in reassignDialog.slots" :key="slot.slotId">
              <label class="cln-check">
                <input v-model="reassignDialog.targetSlotId" type="radio" :value="slot.slotId" />
                <span>
                  <strong>{{ slot.doctorName }} · {{ slot.departmentName }}</strong>
                  <small class="cln-muted">{{ slot.startTime }}–{{ slot.endTime }} · 余 {{ slot.available }}</small>
                </span>
              </label>
            </li>
          </ul>
          <label class="cln-field">
            <span>改约原因</span>
            <input v-model="reassignDialog.reason" type="text" maxlength="200" />
          </label>
          <div v-if="reassignDialog.error" class="cln-alert danger">{{ reassignDialog.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="reassignDialog.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="reassignDialog.submitting" @click="submitReassign">确认改约</button>
        </footer>
      </div>
    </div>
  </section>
</template>
