<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import StoreFormDialog from './StoreFormDialog.vue'
import RegisterFormDialog from './RegisterFormDialog.vue'
import OpenShiftDialog from './OpenShiftDialog.vue'
import CloseShiftDialog from './CloseShiftDialog.vue'
import DaycloseDialog from './DaycloseDialog.vue'
import { REGISTER_STATUSES, SHIFT_STATUSES, STORE_STATUSES } from '../../constants'
import { cashierActionStates, retailActionStates } from '../../permissions'
import { currency, timeText } from '../../format'

const props = defineProps({
  storeId: { type: String, default: '' },
  store: { type: Object, default: null },
  client: { type: Object, required: true },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['toast'])

const { stores, setStore, loadStores, workspace, setRegister, userName } = inject('pos')

const registers = reactive({ items: [], loading: false, error: '' })
const shifts = reactive({ items: [], loading: false, error: '' })
const shiftFilter = ref('ALL')
const dialogs = reactive({ store: false, register: false, open: false, close: false, dayclose: false })
const errors = reactive({ store: '', register: '', shift: '', dayclose: '' })
const submitting = reactive({ store: false, register: false, shift: false, dayclose: false })
const closingShift = ref(null)

const storeActions = computed(() => retailActionStates({ permissionSet: props.permissionSet }))
const shiftActions = computed(() => cashierActionStates({
  shift: closingShift.value,
  register: registers.items[0] || null,
  permissionSet: props.permissionSet
}))
const canDayclose = computed(() => shiftActions.value.dayclose.visible)

const filteredShifts = computed(() => shifts.items.filter(item =>
  shiftFilter.value === 'ALL' || item.status === shiftFilter.value))

const openShiftByRegister = computed(() => {
  const map = new Map()
  shifts.items.filter(item => item.status === 'OPEN').forEach(item => map.set(item.registerId, item))
  return map
})

async function loadRegisters() {
  if (!props.storeId) {
    registers.items = []
    return
  }
  registers.loading = true
  registers.error = ''
  try {
    registers.items = await props.client.registers(props.storeId) || []
  } catch (error) {
    registers.items = []
    registers.error = error.message
  } finally {
    registers.loading = false
  }
}

async function loadShifts() {
  if (!props.storeId) {
    shifts.items = []
    return
  }
  shifts.loading = true
  shifts.error = ''
  try {
    shifts.items = await props.client.shifts({ storeId: props.storeId }) || []
  } catch (error) {
    shifts.items = []
    shifts.error = error.message
  } finally {
    shifts.loading = false
  }
}

async function reload() {
  await Promise.all([loadRegisters(), loadShifts()])
}

onMounted(reload)
watch(() => props.storeId, reload)

function chooseStore(id) {
  setStore(id)
}

async function submitStore(body) {
  errors.store = ''
  submitting.store = true
  try {
    const created = await props.client.createStore(body)
    dialogs.store = false
    await loadStores({ silent: true })
    setStore(created.id)
    emit('toast', `门店 ${created.name} 已创建`)
  } catch (error) {
    errors.store = error.message
  } finally {
    submitting.store = false
  }
}

async function submitRegister(body) {
  errors.register = ''
  submitting.register = true
  try {
    const created = await props.client.createRegister(props.storeId, body)
    dialogs.register = false
    await loadRegisters()
    setRegister(created.id)
    emit('toast', `收银台 ${created.name} 已创建`)
  } catch (error) {
    errors.register = error.message
  } finally {
    submitting.register = false
  }
}

async function submitOpenShift(body) {
  errors.shift = ''
  submitting.shift = true
  try {
    const shift = await props.client.openShift({
      ...body,
      storeId: props.storeId,
      registerId: body.registerId,
      cashierName: body.cashierName || userName
    })
    dialogs.open = false
    if (shift.registerId) {
      setRegister(shift.registerId)
    }
    await loadShifts()
    emit('toast', `${shift.registerNo} 开班成功，备用金 ${currency(shift.openingCash)}`)
  } catch (error) {
    errors.shift = error.message
  } finally {
    submitting.shift = false
  }
}

function openCloseDialog(shift) {
  closingShift.value = shift
  errors.shift = ''
  dialogs.close = true
}

async function submitCloseShift(body) {
  if (!closingShift.value) {
    return
  }
  errors.shift = ''
  submitting.shift = true
  try {
    const result = await props.client.closeShift({ ...body, shiftId: closingShift.value.id })
    dialogs.close = false
    await loadShifts()
    emit('toast', `交班完成，长短款 ${currency(result.differenceAmount)}`)
  } catch (error) {
    errors.shift = error.message
  } finally {
    submitting.shift = false
  }
}

async function submitDayclose(body) {
  errors.dayclose = ''
  submitting.dayclose = true
  try {
    const result = await props.client.dayclose({ ...body, storeId: props.storeId })
    dialogs.dayclose = false
    emit('toast', `日结完成：${result.daycloseNo}，实收 ${currency(result.netAmount)}`)
  } catch (error) {
    errors.dayclose = error.message
  } finally {
    submitting.dayclose = false
  }
}

function openShiftDialog(register) {
  if (register) {
    setRegister(register.id)
  }
  errors.shift = ''
  dialogs.open = true
}
</script>

<template>
  <div v-if="!storeId" class="pos-card pos-denied">
    <h3>请选择营业门店</h3>
    <p class="pos-muted">门店与收银台均通过接口动态加载，请在顶部选择门店。</p>
  </div>

  <div v-else class="pos-page-stack">
    <div class="pos-store-grid">
      <button
        v-for="item in stores.items"
        :key="item.id"
        class="pos-store-card"
        :class="{ active: item.id === storeId }"
        type="button"
        @click="chooseStore(item.id)"
      >
        <span class="pos-store-card-top">
          <strong>{{ item.name }}</strong>
          <StatusBadge :status="item.status" :label="item.statusLabel" :dictionary="STORE_STATUSES" />
        </span>
        <span class="pos-store-card-meta">{{ item.storeNo }} · {{ item.region || '未分区域' }}</span>
        <span class="pos-store-card-meta">{{ item.address || '未填写地址' }}</span>
        <span class="pos-store-card-foot">
          <span>{{ item.registerCount }} 个收银台</span>
          <span>{{ item.contactName || '—' }} {{ item.contactPhone || '' }}</span>
        </span>
      </button>
    </div>

    <div class="pos-card">
      <div class="pos-card-head">
        <div class="pos-card-title">
          门店与收银台
          <em>{{ store?.name }} · {{ store?.storeNo }}</em>
        </div>
        <div class="pos-actions">
          <button
            v-if="storeActions.createStore.visible"
            class="pos-btn small"
            type="button"
            @click="errors.store = ''; dialogs.store = true"
          >新建门店</button>
          <button
            v-if="storeActions.createRegister.visible"
            class="pos-btn primary small"
            type="button"
            @click="errors.register = ''; dialogs.register = true"
          >新增收银台</button>
          <button
            v-if="canDayclose"
            class="pos-btn small"
            type="button"
            @click="errors.dayclose = ''; dialogs.dayclose = true"
          >门店日结</button>
        </div>
      </div>
      <div class="pos-card-body">
        <p class="pos-hint">
          门店、收银台与商品均来自接口，不在前端写死；同一收银台只允许一个当班班次，开班后方可收款。
        </p>
        <StatusState v-if="registers.loading" state="loading" title="正在加载收银台…" />
        <StatusState v-else-if="registers.error" state="error" :description="registers.error" @retry="loadRegisters" />
        <StatusState
          v-else-if="!registers.items.length"
          state="empty"
          title="该门店暂无收银台"
          description="请新增收银台后再开班收款。"
        />
        <div v-else class="pos-register-grid">
          <div v-for="register in registers.items" :key="register.id" class="pos-register-card">
            <div class="pos-register-head">
              <strong>{{ register.name }}</strong>
              <StatusBadge :status="register.status" :label="register.statusLabel" :dictionary="REGISTER_STATUSES" />
            </div>
            <span class="pos-cell-sub">{{ register.registerNo }} · {{ register.remark || '未填写备注' }}</span>
            <div class="pos-register-foot">
              <span v-if="openShiftByRegister.get(register.id)" class="pos-badge ok">
                当班 {{ openShiftByRegister.get(register.id).cashierName || '—' }}
              </span>
              <span v-else class="pos-badge gray">未开班</span>
              <button
                v-if="!openShiftByRegister.get(register.id) && shiftActions.openShift.visible"
                class="pos-link-btn"
                type="button"
                :disabled="register.status !== 'ACTIVE'"
                @click="openShiftDialog(register)"
              >开班</button>
              <button
                v-else-if="openShiftByRegister.get(register.id) && shiftActions.closeShift.visible"
                class="pos-link-btn"
                type="button"
                @click="openCloseDialog(openShiftByRegister.get(register.id))"
              >交班</button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="pos-card">
      <div class="pos-card-head">
        <div class="pos-card-title">班次记录 <em>{{ filteredShifts.length }} 条</em></div>
        <div class="pos-actions">
          <select v-model="shiftFilter" class="pos-select" style="width: 130px;" aria-label="班次状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in SHIFT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
          <button class="pos-btn small" type="button" @click="reload">刷新</button>
        </div>
      </div>
      <div class="pos-card-body">
        <StatusState v-if="shifts.loading" state="loading" title="正在加载班次…" />
        <StatusState v-else-if="shifts.error" state="error" :description="shifts.error" @retry="loadShifts" />
        <StatusState v-else-if="!filteredShifts.length" state="empty" title="没有符合条件的班次" />
        <div v-else class="pos-table-wrap" style="box-shadow: none;">
          <table class="pos-table" style="min-width: 980px;">
            <thead>
              <tr>
                <th>班次号</th>
                <th>收银台</th>
                <th>收银员</th>
                <th class="is-right">备用金</th>
                <th class="is-right">现金销售</th>
                <th class="is-right">现金退款</th>
                <th class="is-right">应缴现金</th>
                <th class="is-right">实点</th>
                <th class="is-right">长短款</th>
                <th>状态</th>
                <th class="is-right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="shift in filteredShifts" :key="shift.id">
                <td>
                  <span class="pos-cell-main">{{ shift.shiftNo }}</span>
                  <span class="pos-cell-sub">{{ timeText(shift.openedAt) }} 开班</span>
                </td>
                <td>{{ shift.registerNo }}</td>
                <td>{{ shift.cashierName || '—' }}</td>
                <td class="is-right pos-num">{{ currency(shift.openingCash) }}</td>
                <td class="is-right pos-num">{{ currency(shift.cashSales) }}</td>
                <td class="is-right pos-num">{{ currency(shift.cashRefunds) }}</td>
                <td class="is-right pos-num">{{ currency(shift.expectedCash) }}</td>
                <td class="is-right pos-num">{{ shift.countedCash === null ? '—' : currency(shift.countedCash) }}</td>
                <td class="is-right pos-num" :class="shift.differenceAmount === null ? '' : (shift.differenceAmount === 0 ? 'pos-ok-text' : 'pos-danger-text')">
                  {{ shift.differenceAmount === null ? '—' : currency(shift.differenceAmount) }}
                </td>
                <td>
                  <StatusBadge :status="shift.status" :label="shift.statusLabel" :dictionary="SHIFT_STATUSES" />
                </td>
                <td class="is-right">
                  <button
                    v-if="shift.status === 'OPEN' && shiftActions.closeShift.visible"
                    class="pos-link-btn"
                    type="button"
                    @click="openCloseDialog(shift)"
                  >交班</button>
                  <span v-else class="pos-muted" style="font-size: 11px;">{{ timeText(shift.closedAt) }}</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>

  <StoreFormDialog
    v-if="dialogs.store"
    :submitting="submitting.store"
    :error="errors.store"
    @close="dialogs.store = false"
    @submit="submitStore"
  />
  <RegisterFormDialog
    v-if="dialogs.register"
    :store-name="store?.name || '当前门店'"
    :submitting="submitting.register"
    :error="errors.register"
    @close="dialogs.register = false"
    @submit="submitRegister"
  />
  <OpenShiftDialog
    v-if="dialogs.open"
    :registers="registers.items"
    :default-register-id="workspace.registerId || registers.items[0]?.id || ''"
    :store-name="store?.name || '当前门店'"
    :submitting="submitting.shift"
    :error="errors.shift"
    @close="dialogs.open = false"
    @submit="submitOpenShift"
  />
  <CloseShiftDialog
    v-if="dialogs.close && closingShift"
    :shift="closingShift"
    :submitting="submitting.shift"
    :error="errors.shift"
    @close="dialogs.close = false"
    @submit="submitCloseShift"
  />
  <DaycloseDialog
    v-if="dialogs.dayclose"
    :store-name="store?.name || '当前门店'"
    :submitting="submitting.dayclose"
    :error="errors.dayclose"
    @close="dialogs.dayclose = false"
    @submit="submitDayclose"
  />
</template>
