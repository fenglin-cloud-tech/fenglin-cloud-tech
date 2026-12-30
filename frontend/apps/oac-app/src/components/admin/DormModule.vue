<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { DORM_ASSIGNMENT_STATUS_MAP, DORM_ROOM_STATUSES } from '../../constants'
import { todayISO } from '../../format'

const props = defineProps({
  rooms: { type: Array, default: () => [] },
  assignments: { type: Array, default: () => [] },
  filter: { type: String, default: 'ALL' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canManage: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false }
})

const emit = defineEmits(['filter-change', 'retry', 'assign', 'checkout'])

const assignOpen = ref(false)
const checkoutTarget = ref(null)
const formError = ref('')

const assignForm = reactive({
  roomId: '',
  employeeName: '',
  employeeId: '',
  department: '',
  checkInDate: todayISO(),
  note: ''
})

const checkoutForm = reactive({ checkOutDate: todayISO(), note: '' })

const stats = computed(() => ({
  capacity: props.rooms.reduce((sum, item) => sum + item.capacity, 0),
  occupied: props.rooms.reduce((sum, item) => sum + item.occupied, 0),
  available: props.rooms.filter(item => item.status === 'AVAILABLE').length,
  maintenance: props.rooms.filter(item => item.status === 'MAINTENANCE').length
}))

const availableRooms = computed(() =>
  props.rooms.filter(item => item.status === 'AVAILABLE' && item.occupied < item.capacity))

function roomState(room) {
  return DORM_ROOM_STATUSES[room.status] || DORM_ROOM_STATUSES.AVAILABLE
}

function assignmentState(item) {
  return DORM_ASSIGNMENT_STATUS_MAP[item.status] || DORM_ASSIGNMENT_STATUS_MAP.ACTIVE
}

function genderLabel(value) {
  return value === 'FEMALE' ? '女生宿舍' : value === 'MALE' ? '男生宿舍' : '不限'
}

function occupancyRate(room) {
  return room.capacity ? Math.round((room.occupied / room.capacity) * 100) : 0
}

function changeFilter(event) {
  emit('filter-change', event.target.value)
}

function openAssign(room = null) {
  Object.assign(assignForm, {
    roomId: room?.id || availableRooms.value[0]?.id || '',
    employeeName: '',
    employeeId: '',
    department: '',
    checkInDate: todayISO(),
    note: ''
  })
  formError.value = ''
  assignOpen.value = true
}

function submitAssign() {
  if (!assignForm.roomId) {
    formError.value = '请选择可入住房间'
    return
  }
  if (!assignForm.employeeName.trim()) {
    formError.value = '请填写入住员工姓名'
    return
  }
  formError.value = ''
  emit('assign', {
    roomId: assignForm.roomId,
    employeeId: assignForm.employeeId.trim(),
    employeeName: assignForm.employeeName.trim(),
    department: assignForm.department.trim(),
    checkInDate: assignForm.checkInDate,
    note: assignForm.note.trim()
  })
  assignOpen.value = false
}

function openCheckout(item) {
  checkoutTarget.value = item
  checkoutForm.checkOutDate = todayISO()
  checkoutForm.note = ''
  formError.value = ''
}

function submitCheckout() {
  formError.value = ''
  emit('checkout', {
    id: checkoutTarget.value.id,
    checkOutDate: checkoutForm.checkOutDate,
    note: checkoutForm.note.trim()
  })
  checkoutTarget.value = null
}
</script>

<template>
  <section class="oac-card oac-admin-panel" aria-label="宿舍分配">
    <header class="oac-admin-toolbar">
      <div class="oac-filters">
        <label class="oac-field">
          <span class="oac-field-label">住宿状态</span>
          <select class="oac-select" :value="filter" aria-label="住宿状态筛选" @change="changeFilter">
            <option value="ALL">全部记录</option>
            <option value="ACTIVE">在住</option>
            <option value="CHECKED_OUT">已退宿</option>
          </select>
        </label>
      </div>
      <div class="oac-toolbar-right">
        <button
          class="oac-btn primary"
          type="button"
          :disabled="!canManage || actionLoading"
          :title="canManage ? '分配宿舍' : '缺少 oac:admin:write 权限'"
          @click="openAssign()"
        >
          分配宿舍
        </button>
      </div>
    </header>

    <div class="oac-admin-stats">
      <div class="oac-admin-stat">
        <span>总床位</span>
        <strong class="oac-num">{{ stats.capacity }}</strong>
      </div>
      <div class="oac-admin-stat is-info">
        <span>已入住</span>
        <strong class="oac-num">{{ stats.occupied }}</strong>
      </div>
      <div class="oac-admin-stat is-ok">
        <span>可入住房间</span>
        <strong class="oac-num">{{ stats.available }}</strong>
      </div>
      <div class="oac-admin-stat is-danger">
        <span>维修中</span>
        <strong class="oac-num">{{ stats.maintenance }}</strong>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载宿舍与住宿记录…" compact />
    <StatusState
      v-else-if="error"
      state="error"
      title="宿舍数据加载失败"
      :description="error"
      compact
      @retry="emit('retry')"
    />
    <template v-else>
      <div class="oac-dorm-grid">
        <article
          v-for="room in rooms"
          :key="room.id"
          class="oac-dorm-card"
          :class="{ 'is-full': room.status === 'FULL', 'is-maintenance': room.status === 'MAINTENANCE' }"
        >
          <header class="oac-dorm-head">
            <div>
              <span class="oac-kicker">
                {{ room.building }}<template v-if="room.floor"> · {{ room.floor }}F</template>
              </span>
              <h3 class="oac-num">{{ room.roomNo }}</h3>
            </div>
            <StatusBadge :label="roomState(room).label" :tone="roomState(room).tone" />
          </header>
          <p class="oac-muted">{{ genderLabel(room.gender) }} · ¥{{ room.monthlyFee }}/月</p>
          <div class="oac-dorm-bar" :aria-label="`入住 ${room.occupied} / ${room.capacity}`">
            <span :style="{ width: `${occupancyRate(room)}%` }"></span>
          </div>
          <div class="oac-dorm-meta">
            <span class="oac-num">{{ room.occupied }} / {{ room.capacity }} 床位</span>
            <button
              v-if="room.status === 'AVAILABLE'"
              class="oac-btn small ghost"
              type="button"
              :disabled="!canManage || actionLoading"
              @click="openAssign(room)"
            >
              分配
            </button>
            <span v-else-if="room.status === 'FULL'" class="oac-muted">满员</span>
            <span v-else class="oac-muted">暂停分配</span>
          </div>
        </article>
      </div>

      <section class="oac-admin-subpanel" aria-label="住宿记录">
        <header class="oac-admin-subhead">
          <div>
            <span class="oac-kicker">ASSIGNMENTS</span>
            <h3>住宿记录</h3>
          </div>
          <span class="oac-muted">{{ assignments.length }} 条</span>
        </header>
        <StatusState
          v-if="!assignments.length"
          state="empty"
          title="没有匹配的住宿记录"
          description="调整住宿状态筛选，或为员工分配宿舍。"
          compact
        />
        <div v-else class="oac-admin-table-wrap">
          <table class="oac-table oac-admin-table">
            <thead>
              <tr>
                <th>员工</th>
                <th>部门</th>
                <th>房间</th>
                <th>入住日期</th>
                <th>退宿日期</th>
                <th>状态</th>
                <th class="is-actions">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in assignments" :key="item.id">
                <td>
                  <strong>{{ item.employeeName }}</strong>
                  <div class="oac-muted oac-num">{{ item.employeeId || '—' }}</div>
                </td>
                <td>{{ item.department || '—' }}</td>
                <td class="oac-num">{{ item.building }} {{ item.roomNo }}</td>
                <td class="oac-num">{{ item.checkInDate }}</td>
                <td class="oac-num">{{ item.checkOutDate || '—' }}</td>
                <td><StatusBadge :label="assignmentState(item).label" :tone="assignmentState(item).tone" /></td>
                <td class="is-actions">
                  <button
                    v-if="item.status === 'ACTIVE'"
                    class="oac-btn small ghost"
                    type="button"
                    :disabled="!canManage || actionLoading"
                    :title="canManage ? '办理退宿' : '缺少 oac:admin:write 权限'"
                    @click="openCheckout(item)"
                  >
                    退宿
                  </button>
                  <span v-else class="oac-muted">已办结</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <p v-if="!canManage" class="oac-hint">
      当前账号缺少 <code>oac:admin:write</code> 或 <code>oac:admin:approve</code>，
      宿舍分配与退宿按钮为禁用状态，仅可查看房间与在住信息。
    </p>
  </section>

  <div v-if="assignOpen" class="oac-modal-backdrop" role="presentation" @click.self="assignOpen = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="分配宿舍">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">DORM ASSIGNMENT</span>
          <h2>分配宿舍</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="assignOpen = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">可入住房间 *</span>
          <select v-model="assignForm.roomId" class="oac-select" aria-label="可入住房间">
            <option v-for="room in availableRooms" :key="room.id" :value="room.id">
              {{ room.building }} {{ room.roomNo }} · {{ room.occupied }}/{{ room.capacity }} 床位 ·
              {{ genderLabel(room.gender) }}
            </option>
          </select>
        </label>
        <p v-if="!availableRooms.length" class="oac-form-error" role="alert">
          当前没有可入住房间，请先办理退宿或结束维修。
        </p>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">员工姓名 *</span>
            <input v-model="assignForm.employeeName" class="oac-input" placeholder="如：周予安" aria-label="员工姓名" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">员工编号</span>
            <input v-model="assignForm.employeeId" class="oac-input" placeholder="如：u_zhou" aria-label="员工编号" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">部门</span>
            <input v-model="assignForm.department" class="oac-input" placeholder="如：平台研发部" aria-label="部门" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">入住日期</span>
            <input v-model="assignForm.checkInDate" class="oac-input" type="date" aria-label="入住日期" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">备注</span>
            <textarea v-model="assignForm.note" class="oac-textarea" rows="2" placeholder="床位偏好、租期等" aria-label="分配备注"></textarea>
          </label>
        </div>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="assignOpen = false">取消</button>
        <button
          class="oac-btn primary"
          type="button"
          :disabled="actionLoading || !availableRooms.length"
          @click="submitAssign"
        >
          确认分配
        </button>
      </footer>
    </section>
  </div>

  <div v-if="checkoutTarget" class="oac-modal-backdrop" role="presentation" @click.self="checkoutTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="办理退宿">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">CHECK OUT</span>
          <h2>办理退宿</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="checkoutTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">
          {{ checkoutTarget.employeeName }} · {{ checkoutTarget.building }} {{ checkoutTarget.roomNo }}
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">退宿日期</span>
          <input v-model="checkoutForm.checkOutDate" class="oac-input" type="date" aria-label="退宿日期" />
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">退宿说明</span>
          <textarea v-model="checkoutForm.note" class="oac-textarea" rows="2" placeholder="钥匙归还、房间检查等" aria-label="退宿说明"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="checkoutTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitCheckout">确认退宿</button>
      </footer>
    </section>
  </div>
</template>
