<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { MEETING_ROOMS, MEETING_STATUS_MAP, RSVP_META } from '../constants'
import { fmtFullDate, fmtRange, fmtTime, initials, monthLabel, monthMatrix, relativeDay, weekdayLabel } from '../format'

const props = defineProps({
  meetings: { type: Array, default: () => [] },
  month: { type: String, default: '' },
  selectedDate: { type: String, default: '' },
  selected: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  detailLoading: { type: Boolean, default: false },
  detailError: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' },
  rooms: { type: Array, default: () => MEETING_ROOMS },
  users: { type: Array, default: () => [] }
})

const emit = defineEmits(['month-change', 'date-change', 'select', 'book', 'save-minutes', 'retry'])

const showBooking = ref(false)
const formError = ref('')
const minutesDraft = ref('')

const booking = reactive({
  title: '',
  roomId: 'room_yunshu',
  date: props.selectedDate,
  startTime: '10:00',
  endTime: '11:00',
  participantIds: [],
  agenda: ''
})

watch(() => props.selected, value => {
  minutesDraft.value = value?.minutes || ''
}, { immediate: true })

watch(() => props.selectedDate, value => {
  if (value) {
    booking.date = value
  }
}, { immediate: true })

const year = computed(() => {
  const [value] = String(props.month || '').split('-')
  return Number(value) || new Date().getFullYear()
})
const monthNumber = computed(() => {
  const [, value] = String(props.month || '').split('-')
  return Number(value) || new Date().getMonth() + 1
})

const grid = computed(() => monthMatrix(year.value, monthNumber.value))
const monthText = computed(() => monthLabel(year.value, monthNumber.value))
const dayMeetings = computed(() =>
  props.meetings
    .filter(item => String(item.startAt).slice(0, 10) === props.selectedDate)
    .sort((a, b) => String(a.startAt).localeCompare(String(b.startAt))))

const statusMeta = computed(() =>
  MEETING_STATUS_MAP[props.selected?.status] || MEETING_STATUS_MAP.BOOKED)
const dayHeading = computed(() => {
  const relative = relativeDay(props.selectedDate)
  const weekday = weekdayLabel(props.selectedDate)
  return relative === weekday ? relative : `${relative} · ${weekday}`
})
const selectedRoom = computed(() =>
  props.rooms.find(room => room.id === props.selected?.roomId) || null)

function countOf(date) {
  return props.meetings.filter(item =>
    String(item.startAt).slice(0, 10) === date && item.status !== 'CANCELLED').length
}

function shiftMonth(offset) {
  emit('month-change', offset)
}

function goToday() {
  emit('date-change', new Date().toISOString().slice(0, 10))
}

function hasSelected(date) {
  return dayMeetings.value.some(item => item.id === props.selected?.id)
}

function openBooking() {
  Object.assign(booking, {
    title: '',
    roomId: 'room_yunshu',
    date: props.selectedDate,
    startTime: '10:00',
    endTime: '11:00',
    participantIds: [],
    agenda: ''
  })
  formError.value = ''
  showBooking.value = true
}

function toggleParticipant(id) {
  const index = booking.participantIds.indexOf(id)
  if (index >= 0) {
    booking.participantIds.splice(index, 1)
  } else {
    booking.participantIds.push(id)
  }
}

function submitBooking() {
  if (!booking.title.trim()) {
    formError.value = '请填写会议主题'
    return
  }
  if (booking.endTime <= booking.startTime) {
    formError.value = '结束时间需晚于开始时间'
    return
  }
  if (!booking.participantIds.length) {
    formError.value = '请至少选择一位参会人'
    return
  }
  const room = props.rooms.find(item => item.id === booking.roomId)
  formError.value = ''
  emit('book', {
    ...booking,
    title: booking.title.trim(),
    roomName: room?.name || '会议室',
    participants: props.users
      .filter(user => booking.participantIds.includes(user.id))
      .map(user => ({ ...user })),
    agenda: booking.agenda
      .split('\n')
      .map(line => line.trim())
      .filter(Boolean)
  })
  showBooking.value = false
}

function submitMinutes() {
  emit('save-minutes', { id: props.selected.id, minutes: minutesDraft.value.trim() })
}

function rsvpTone(rsvp) {
  return RSVP_META[rsvp]?.tone || 'gray'
}

function rsvpLabel(rsvp) {
  return RSVP_META[rsvp]?.label || '待回复'
}
</script>

<template>
  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <div class="oac-meeting-layout">
    <div class="oac-meeting-left">
      <section class="oac-card oac-calendar-card">
        <header class="oac-calendar-head">
          <div>
            <span class="oac-kicker">MEETING CALENDAR</span>
            <h2>{{ monthText }}</h2>
          </div>
          <div class="oac-calendar-nav">
            <button class="oac-icon-btn" type="button" aria-label="上个月" @click="shiftMonth(-1)">‹</button>
            <button class="oac-btn small ghost" type="button" @click="goToday">今天</button>
            <button class="oac-icon-btn" type="button" aria-label="下个月" @click="shiftMonth(1)">›</button>
            <button
              v-if="canWrite"
              class="oac-btn small primary"
              type="button"
              style="margin-left: 6px;"
              @click="openBooking"
            >
              预约会议
            </button>
          </div>
        </header>

        <StatusState v-if="loading" state="loading" title="正在加载会议日历…" compact />
        <StatusState
          v-else-if="error"
          state="error"
          title="会议日历加载失败"
          :description="error"
          compact
          @retry="emit('retry')"
        />
        <template v-else>
          <div class="oac-calendar-weekdays" aria-hidden="true">
            <span v-for="day in ['一', '二', '三', '四', '五', '六', '日']" :key="day">{{ day }}</span>
          </div>
          <div class="oac-calendar-grid" role="grid" aria-label="会议月历">
            <button
              v-for="cell in grid.flat()"
              :key="cell.date"
              class="oac-calendar-cell"
              :class="{
                'is-out': !cell.inMonth,
                'is-today': cell.isToday,
                'is-selected': cell.date === selectedDate,
                'has-meeting': countOf(cell.date) > 0
              }"
              type="button"
              role="gridcell"
              :aria-label="`${fmtFullDate(cell.date)} ${weekdayLabel(cell.date)}，${countOf(cell.date)} 场会议`"
              @click="emit('date-change', cell.date)"
            >
              <span class="oac-calendar-day">{{ cell.day }}</span>
              <span v-if="countOf(cell.date)" class="oac-calendar-count oac-num">{{ countOf(cell.date) }}</span>
              <span v-if="countOf(cell.date)" class="oac-calendar-dot" aria-hidden="true"></span>
            </button>
          </div>

          <div class="oac-room-strip">
            <span class="oac-kicker">MEETING ROOMS</span>
            <div class="oac-room-list">
              <div v-for="room in rooms" :key="room.id" class="oac-room">
                <span class="oac-room-name">{{ room.name }}</span>
                <span class="oac-muted">{{ room.floor }} · {{ room.capacity }} 人</span>
                <span class="oac-room-equip">{{ room.equipment }}</span>
              </div>
            </div>
          </div>
        </template>
      </section>
    </div>

    <div class="oac-meeting-right">
      <section class="oac-card">
        <header class="oac-panel-head">
          <div>
            <h2>{{ dayHeading }}</h2>
            <span class="oac-muted">{{ fmtFullDate(selectedDate) }} · {{ dayMeetings.length }} 场会议</span>
          </div>
          <button v-if="canWrite" class="oac-btn small" type="button" @click="openBooking">新增预约</button>
          <span v-else class="oac-readonly-chip" title="缺少 oac:meeting:write 权限">会议只读</span>
        </header>
        <ul v-if="dayMeetings.length" class="oac-day-agenda">
          <li
            v-for="meeting in dayMeetings"
            :key="meeting.id"
            class="oac-day-meeting"
            :class="{ active: selected && selected.id === meeting.id }"
            role="button"
            tabindex="0"
            @click="emit('select', meeting.id)"
            @keyup.enter="emit('select', meeting.id)"
          >
            <div class="oac-day-time">
              <strong class="oac-num">{{ fmtTime(meeting.startAt) }}</strong>
              <span class="oac-num">{{ fmtTime(meeting.endAt) }}</span>
            </div>
            <div class="oac-day-body">
              <span class="oac-day-title">{{ meeting.title }}</span>
              <span class="oac-muted">{{ meeting.room }} · {{ meeting.organizer }} · {{ meeting.participants.length }} 人</span>
            </div>
            <StatusBadge :label="MEETING_STATUS_MAP[meeting.status].label" :tone="MEETING_STATUS_MAP[meeting.status].tone" />
          </li>
        </ul>
        <div v-else class="oac-inline-empty">当天暂无会议，可预约会议室或查看其他日期。</div>
      </section>

      <section class="oac-card oac-meeting-detail">
        <StatusState v-if="detailLoading" state="loading" title="正在加载会议详情…" compact />
        <StatusState
          v-else-if="detailError"
          state="error"
          title="会议详情加载失败"
          :description="detailError"
          compact
          @retry="emit('select', selected?.id)"
        />
        <StatusState
          v-else-if="!selected || !hasSelected(selectedDate)"
          state="empty"
          compact
          title="选择一场会议查看详情"
          description="可查看参会人回执、会议议程并记录会议纪要。"
        />
        <template v-else>
          <header class="oac-detail-head">
            <div class="oac-detail-badges">
              <StatusBadge :label="statusMeta.label" :tone="statusMeta.tone" />
              <span class="oac-chip">{{ selected.type }}</span>
              <span class="oac-chip">{{ selected.room }}</span>
            </div>
            <h1>{{ selected.title }}</h1>
            <div class="oac-detail-meta">
              <span>{{ fmtRange(selected.startAt, selected.endAt) }}</span>
              <span>{{ selected.organizer }} 发起</span>
              <span>{{ selected.participants.length }} 位参会人</span>
              <span v-if="selectedRoom">容量 {{ selectedRoom.capacity }} 人</span>
            </div>
          </header>

          <section class="oac-detail-section">
            <h3>会议议程</h3>
            <ol v-if="selected.agenda.length" class="oac-agenda-list">
              <li v-for="(item, index) in selected.agenda" :key="index">{{ item }}</li>
            </ol>
            <p v-else class="oac-inline-empty">未填写议程。</p>
          </section>

          <section class="oac-detail-section">
            <h3>参会人 <span class="oac-muted">({{ selected.participants.length }})</span></h3>
            <ul class="oac-participant-list">
              <li v-for="person in selected.participants" :key="person.id">
                <span class="oac-avatar tiny" aria-hidden="true">{{ initials(person.name) }}</span>
                <div class="oac-participant-main">
                  <span class="oac-participant-name">{{ person.name }} <span class="oac-chip">{{ person.role }}</span></span>
                  <span class="oac-muted">{{ person.department }}</span>
                </div>
                <StatusBadge :label="rsvpLabel(person.rsvp)" :tone="rsvpTone(person.rsvp)" />
              </li>
            </ul>
          </section>

          <section class="oac-detail-section">
            <div class="oac-receipt-head">
              <h3>会议纪要</h3>
              <span v-if="selected.minutesUpdatedAt" class="oac-muted">
                更新于 {{ fmtTime(selected.minutesUpdatedAt) }}
              </span>
            </div>
            <template v-if="canWrite">
              <textarea
                v-model="minutesDraft"
                class="oac-textarea"
                rows="5"
                aria-label="会议纪要"
                placeholder="记录会议结论、决议与行动项，保存后会议状态更新为已完成。"
              ></textarea>
              <div class="oac-form-actions">
                <button
                  class="oac-btn primary small"
                  type="button"
                  :disabled="actionLoading"
                  @click="submitMinutes"
                >
                  保存纪要
                </button>
                <span class="oac-muted">保存后同步参会人与任务负责人</span>
              </div>
            </template>
            <p v-else-if="selected.minutes" class="oac-minutes-text">{{ selected.minutes }}</p>
            <p v-else class="oac-inline-empty">
              暂无纪要。缺少 <code>oac:meeting:write</code> 权限，无法编辑会议纪要。
            </p>
          </section>
        </template>
      </section>
    </div>
  </div>

  <div v-if="showBooking" class="oac-modal-backdrop" role="presentation" @click.self="showBooking = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="预约会议">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">BOOK A ROOM</span>
          <h2>预约会议</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showBooking = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">会议主题 *</span>
          <input v-model="booking.title" class="oac-input" placeholder="如：协同办公周例会" aria-label="会议主题" />
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">会议室</span>
            <select v-model="booking.roomId" class="oac-select">
              <option v-for="room in rooms" :key="room.id" :value="room.id">
                {{ room.name }}（{{ room.capacity }} 人）
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">日期</span>
            <input v-model="booking.date" class="oac-input" type="date" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">开始时间</span>
            <input v-model="booking.startTime" class="oac-input" type="time" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">结束时间</span>
            <input v-model="booking.endTime" class="oac-input" type="time" />
          </label>
        </div>
        <div class="oac-field full">
          <span class="oac-field-label">参会人 *</span>
          <div class="oac-participant-picker">
            <button
              v-for="user in users"
              :key="user.id"
              class="oac-pick-chip"
              :class="{ active: booking.participantIds.includes(user.id) }"
              type="button"
              @click="toggleParticipant(user.id)"
            >
              {{ user.name }} · {{ user.department }}
            </button>
          </div>
        </div>
        <label class="oac-field full">
          <span class="oac-field-label">会议议程</span>
          <textarea v-model="booking.agenda" class="oac-textarea" rows="3" placeholder="每行一个议题。"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
        <p class="oac-hint">同一会议室同一时段仅允许一场会议，冲突时由服务端拒绝并提示。</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showBooking = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitBooking">
          确认预约
        </button>
      </footer>
    </section>
  </div>
</template>
