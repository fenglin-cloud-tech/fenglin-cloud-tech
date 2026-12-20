<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { VEHICLE_STATUSES, VEHICLE_STATUS_MAP, VEHICLE_TYPES, VEHICLE_TYPE_MAP } from '../../constants'
import { fmtDate, fmtDateTime, fmtTime, todayISO } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  vehicles: { type: Array, default: () => [] },
  filters: { type: Object, default: () => ({ status: 'ALL', keyword: '' }) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canApply: { type: Boolean, default: false },
  canDispatch: { type: Boolean, default: false },
  canReturn: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'retry', 'apply', 'dispatch', 'return'])

const keyword = ref(props.filters.keyword || '')
const applyOpen = ref(false)
const dispatchTarget = ref(null)
const returnTarget = ref(null)
const formError = ref('')

const applyForm = reactive({
  purpose: '',
  destination: '',
  passengerCount: 1,
  vehicleType: 'SEDAN',
  date: todayISO(),
  startTime: '09:00',
  endTime: '12:00',
  note: ''
})

const dispatchForm = reactive({ vehicleId: '', note: '' })
const returnForm = reactive({ mileage: '', time: '18:00', note: '' })

watch(() => props.filters, value => {
  keyword.value = value.keyword || ''
}, { deep: true })

const stats = computed(() => ({
  pending: props.items.filter(item => item.status === 'PENDING' || item.status === 'APPROVED').length,
  dispatched: props.items.filter(item => item.status === 'DISPATCHED').length,
  returned: props.items.filter(item => item.status === 'RETURNED').length,
  total: props.items.length
}))

const availableVehicles = computed(() =>
  props.vehicles.filter(vehicle => vehicle.status === 'AVAILABLE'))

function statusOf(item) {
  return VEHICLE_STATUS_MAP[item.status] || VEHICLE_STATUS_MAP.PENDING
}

function typeLabel(value) {
  return VEHICLE_TYPE_MAP[value]?.label || value || '—'
}

function submitSearch() {
  emit('search', { ...props.filters, keyword: keyword.value.trim() })
}

function changeStatus(event) {
  emit('search', { ...props.filters, status: event.target.value })
}

function openApply() {
  Object.assign(applyForm, {
    purpose: '',
    destination: '',
    passengerCount: 1,
    vehicleType: 'SEDAN',
    date: todayISO(),
    startTime: '09:00',
    endTime: '12:00',
    note: ''
  })
  formError.value = ''
  applyOpen.value = true
}

function submitApply() {
  if (!applyForm.purpose.trim()) {
    formError.value = '请填写用车事由'
    return
  }
  if (!applyForm.destination.trim()) {
    formError.value = '请填写目的地'
    return
  }
  if (applyForm.endTime <= applyForm.startTime) {
    formError.value = '结束时间需晚于开始时间'
    return
  }
  formError.value = ''
  emit('apply', {
    purpose: applyForm.purpose.trim(),
    destination: applyForm.destination.trim(),
    passengerCount: Number(applyForm.passengerCount) || 1,
    vehicleType: applyForm.vehicleType,
    startTime: `${applyForm.date}T${applyForm.startTime}:00`,
    endTime: `${applyForm.date}T${applyForm.endTime}:00`,
    note: applyForm.note.trim()
  })
  applyOpen.value = false
}

function openDispatch(item) {
  dispatchTarget.value = item
  dispatchForm.vehicleId = availableVehicles.value[0]?.id || ''
  dispatchForm.note = ''
  formError.value = ''
}

function submitDispatch() {
  if (!dispatchForm.vehicleId) {
    formError.value = '请选择可派车辆'
    return
  }
  const vehicle = props.vehicles.find(item => item.id === dispatchForm.vehicleId)
  formError.value = ''
  emit('dispatch', {
    id: dispatchTarget.value.id,
    vehicleId: dispatchForm.vehicleId,
    driverId: vehicle?.driverId || '',
    note: dispatchForm.note.trim()
  })
  dispatchTarget.value = null
}

function openReturn(item) {
  returnTarget.value = item
  returnForm.mileage = ''
  returnForm.time = '18:00'
  returnForm.note = ''
  formError.value = ''
}

function submitReturn() {
  const mileage = Number(returnForm.mileage)
  if (!Number.isFinite(mileage) || mileage < 0) {
    formError.value = '请填写有效的归还里程'
    return
  }
  formError.value = ''
  emit('return', {
    id: returnTarget.value.id,
    mileage,
    returnAt: `${todayISO()}T${returnForm.time}:00`,
    note: returnForm.note.trim()
  })
  returnTarget.value = null
}
</script>

<template>
  <section class="oac-card oac-admin-panel" aria-label="用车申请与派车归还">
    <header class="oac-admin-toolbar">
      <div class="oac-filters">
        <label class="oac-field">
          <span class="oac-field-label">状态</span>
          <select class="oac-select" :value="filters.status" aria-label="用车状态筛选" @change="changeStatus">
            <option v-for="item in VEHICLE_STATUSES" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
        <label class="oac-field">
          <span class="oac-field-label">检索</span>
          <input
            v-model="keyword"
            class="oac-input"
            type="search"
            placeholder="申请单号、事由、目的地或申请人"
            aria-label="检索用车申请"
            @keyup.enter="submitSearch"
          />
        </label>
        <button class="oac-btn" type="button" @click="submitSearch">查询</button>
      </div>
      <div class="oac-toolbar-right">
        <button v-if="canApply" class="oac-btn primary" type="button" @click="openApply">申请用车</button>
        <span v-else class="oac-readonly-chip" title="缺少 oac:admin:write 权限">
          仅可查看，缺少 oac:admin:write
        </span>
      </div>
    </header>

    <div class="oac-admin-stats">
      <div class="oac-admin-stat is-warn">
        <span>待派车</span>
        <strong class="oac-num">{{ stats.pending }}</strong>
      </div>
      <div class="oac-admin-stat is-info">
        <span>用车中</span>
        <strong class="oac-num">{{ stats.dispatched }}</strong>
      </div>
      <div class="oac-admin-stat is-ok">
        <span>已归还</span>
        <strong class="oac-num">{{ stats.returned }}</strong>
      </div>
      <div class="oac-admin-stat">
        <span>申请总数</span>
        <strong class="oac-num">{{ stats.total }}</strong>
      </div>
      <div class="oac-admin-stat is-brass">
        <span>可派车辆</span>
        <strong class="oac-num">{{ availableVehicles.length }} / {{ vehicles.length }}</strong>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载用车申请…" compact />
    <StatusState
      v-else-if="error"
      state="error"
      title="用车申请加载失败"
      :description="error"
      compact
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的用车申请"
      description="调整状态或关键词筛选，或点击「申请用车」提交新的用车需求。"
      compact
    />
    <div v-else class="oac-admin-table-wrap">
      <table class="oac-table oac-admin-table">
        <thead>
          <tr>
            <th>申请单</th>
            <th>事由 / 目的地</th>
            <th>用车时间</th>
            <th>人数 / 车型</th>
            <th>申请人</th>
            <th>车辆 / 司机</th>
            <th>状态</th>
            <th class="is-actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td>
              <strong class="oac-num">{{ item.code }}</strong>
              <div class="oac-muted oac-num">{{ fmtDateTime(item.createdAt) }}</div>
            </td>
            <td>
              <strong>{{ item.purpose }}</strong>
              <div class="oac-muted">{{ item.destination }}</div>
            </td>
            <td class="oac-num">
              {{ fmtDate(item.startAt) }} {{ fmtTime(item.startAt) }}–{{ fmtTime(item.endAt) }}
            </td>
            <td>
              {{ item.passengerCount }} 人
              <div class="oac-muted">{{ typeLabel(item.vehicleType) }}</div>
            </td>
            <td>
              {{ item.applicant }}
              <div class="oac-muted">{{ item.department }}</div>
            </td>
            <td>
              <template v-if="item.vehicleName">
                {{ item.vehicleName }}
                <div class="oac-muted oac-num">{{ item.plateNo }} · {{ item.driverName }}</div>
              </template>
              <span v-else class="oac-muted">待派车</span>
            </td>
            <td>
              <StatusBadge :label="statusOf(item).label" :tone="statusOf(item).tone" />
              <div v-if="item.mileage !== null" class="oac-muted oac-num">{{ item.mileage }} km</div>
            </td>
            <td class="is-actions">
              <button
                v-if="['PENDING', 'APPROVED'].includes(item.status)"
                class="oac-btn small primary"
                type="button"
                :disabled="!canDispatch || actionLoading"
                :title="canDispatch ? '派车' : '缺少 oac:admin:approve 权限'"
                @click="openDispatch(item)"
              >
                派车
              </button>
              <button
                v-else-if="item.status === 'DISPATCHED'"
                class="oac-btn small"
                type="button"
                :disabled="!canReturn || actionLoading"
                :title="canReturn ? '登记归还' : '缺少 oac:admin:approve 权限'"
                @click="openReturn(item)"
              >
                归还
              </button>
              <span v-else class="oac-muted">已办结</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <p v-if="!canDispatch" class="oac-hint">
      当前账号缺少 <code>oac:admin:approve</code>，派车与归还按钮为禁用状态，请联系行政管理员办理。
    </p>
  </section>

  <div v-if="applyOpen" class="oac-modal-backdrop" role="presentation" @click.self="applyOpen = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="申请用车">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">VEHICLE REQUEST</span>
          <h2>申请用车</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="applyOpen = false">×</button>
      </header>
      <div class="oac-modal-body">
        <div class="oac-form-grid">
          <label class="oac-field full">
            <span class="oac-field-label">用车事由 *</span>
            <input v-model="applyForm.purpose" class="oac-input" placeholder="如：客户方案汇报" aria-label="用车事由" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">目的地 *</span>
            <input v-model="applyForm.destination" class="oac-input" placeholder="如：中关村软件园 6 号楼" aria-label="目的地" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">用车日期</span>
            <input v-model="applyForm.date" class="oac-input" type="date" aria-label="用车日期" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">人数</span>
            <input v-model="applyForm.passengerCount" class="oac-input" type="number" min="1" aria-label="乘车人数" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">开始时间</span>
            <input v-model="applyForm.startTime" class="oac-input" type="time" aria-label="开始时间" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">结束时间</span>
            <input v-model="applyForm.endTime" class="oac-input" type="time" aria-label="结束时间" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">车型</span>
            <select v-model="applyForm.vehicleType" class="oac-select" aria-label="车型">
              <option v-for="item in VEHICLE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">备注</span>
            <textarea v-model="applyForm.note" class="oac-textarea" rows="2" placeholder="随行人员、行李或特殊需求" aria-label="用车备注"></textarea>
          </label>
        </div>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">提交后由行政管理员派车，派车结果在工作台与协同首页同步提醒。</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="applyOpen = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitApply">提交申请</button>
      </footer>
    </section>
  </div>

  <div v-if="dispatchTarget" class="oac-modal-backdrop" role="presentation" @click.self="dispatchTarget = null">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="派车">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">DISPATCH VEHICLE</span>
          <h2>派车</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="dispatchTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">
          {{ dispatchTarget.code }} · {{ dispatchTarget.purpose }} · {{ dispatchTarget.passengerCount }} 人
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">可用车辆</span>
          <select v-model="dispatchForm.vehicleId" class="oac-select" aria-label="可用车辆">
            <option v-for="vehicle in availableVehicles" :key="vehicle.id" :value="vehicle.id">
              {{ vehicle.name }} · {{ vehicle.plateNo }} · {{ vehicle.seats }} 座 · {{ vehicle.driverName }}
            </option>
          </select>
        </label>
        <p v-if="!availableVehicles.length" class="oac-form-error" role="alert">
          当前没有可派车辆，请先处理车辆维保或等待车辆归还。
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">派车说明</span>
          <textarea v-model="dispatchForm.note" class="oac-textarea" rows="2" placeholder="集合地点、司机联系方式等" aria-label="派车说明"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="dispatchTarget = null">取消</button>
        <button
          class="oac-btn primary"
          type="button"
          :disabled="actionLoading || !availableVehicles.length"
          @click="submitDispatch"
        >
          确认派车
        </button>
      </footer>
    </section>
  </div>

  <div v-if="returnTarget" class="oac-modal-backdrop" role="presentation" @click.self="returnTarget = null">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="登记归还">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">VEHICLE RETURN</span>
          <h2>登记归还</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="returnTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">{{ returnTarget.code }} · {{ returnTarget.vehicleName }} · {{ returnTarget.plateNo }}</p>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">归还里程（km）*</span>
            <input v-model="returnForm.mileage" class="oac-input" type="number" min="0" aria-label="归还里程" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">归还时间</span>
            <input v-model="returnForm.time" class="oac-input" type="time" aria-label="归还时间" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">车况备注</span>
            <textarea v-model="returnForm.note" class="oac-textarea" rows="2" placeholder="油量、清洁、异常情况" aria-label="车况备注"></textarea>
          </label>
        </div>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="returnTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitReturn">确认归还</button>
      </footer>
    </section>
  </div>
</template>
