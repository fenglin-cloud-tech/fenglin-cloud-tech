<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import {
  BOOKING_END_HOUR,
  BOOKING_START_HOUR,
  BOOKING_STATUS_MAP
} from '../../constants'
import {
  bookingCalendarStyle,
  findBookingConflicts,
  shiftDate,
  weekLabel
} from '../../facility'
import { dateText } from '../../format'

const props = defineProps({
  rooms: { type: Array, default: () => [] },
  bookings: { type: Array, default: () => [] },
  date: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  writeState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) }
})

const emit = defineEmits(['change-date', 'refresh', 'create', 'cancel', 'retry'])

const selectedId = ref('')

const conflicts = computed(() => findBookingConflicts(props.bookings))

const selected = computed(() => props.bookings.find(item => item.id === selectedId.value) || null)

const hours = computed(() => {
  const list = []
  for (let hour = BOOKING_START_HOUR; hour <= BOOKING_END_HOUR; hour += 2) {
    list.push(`${String(hour).padStart(2, '0')}:00`)
  }
  return list
})

function conflictIds() {
  return new Set(conflicts.value.flatMap(item => item.items.map(booking => booking.id)))
}

function bookingTone(booking) {
  return BOOKING_STATUS_MAP[booking.status]?.tone || 'gray'
}

function changeDate(offset) {
  emit('change-date', shiftDate(props.date, offset))
}

function pick(booking) {
  selectedId.value = selectedId.value === booking.id ? '' : booking.id
}

function canCancel(booking) {
  return props.writeState?.allowed && booking.status !== 'CANCELLED'
}
</script>

<template>
  <div class="eam-booking-layout">
    <section class="eam-card">
      <header class="eam-card-head">
        <div>
          <h2>会议室预约日历</h2>
          <span class="eam-head-note">
            {{ dateText(date) }} {{ weekLabel(date) }} · {{ rooms.length }} 间会议室 · 开放 08:00–20:00
          </span>
        </div>
        <div class="eam-filters">
          <button class="eam-btn small" type="button" @click="changeDate(-1)">前一天</button>
          <input
            class="eam-input"
            type="date"
            :value="date"
            aria-label="预约日期"
            style="width: 148px;"
            @change="emit('change-date', $event.target.value)"
          />
          <button class="eam-btn small" type="button" @click="changeDate(1)">后一天</button>
          <button
            class="eam-btn small primary"
            type="button"
            :disabled="!writeState?.allowed"
            :title="writeState?.allowed ? '预约会议室' : writeState?.reason"
            @click="emit('create')"
          >
            预约会议室
          </button>
        </div>
      </header>

      <div class="eam-card-body">
        <div v-if="conflicts.length" class="eam-conflict-banner" role="alert">
          <strong>发现 {{ conflicts.length }} 处时段冲突</strong>
          <ul>
            <li v-for="item in conflicts" :key="item.key">
              {{ item.roomName }} · {{ item.startTime }}–{{ item.endTime }}：
              {{ item.items.map(booking => booking.title).join(' / ') }}
            </li>
          </ul>
          <p class="eam-muted">冲突来自待确认申请与已确认预约的时间重叠，请在审批前协调或调整时段。</p>
        </div>

        <StatusState v-if="error" state="error" title="会议室预约加载失败" :description="error" @retry="emit('retry')" />
        <StatusState v-else-if="loading && !bookings.length" state="loading" title="正在加载会议室预约…" />
        <StatusState v-else-if="!rooms.length" state="empty" title="暂无可用会议室" description="请先在设施基础数据中维护会议室。" />
        <template v-else>
          <div class="eam-calendar">
            <div class="eam-calendar-ruler">
              <span class="eam-calendar-ruler-label">会议室</span>
              <div class="eam-calendar-ruler-track">
                <span
                  v-for="hour in hours"
                  :key="hour"
                  class="eam-calendar-tick"
                  :style="{
                    left: `${((Number(hour.slice(0, 2)) - BOOKING_START_HOUR) / (BOOKING_END_HOUR - BOOKING_START_HOUR)) * 100}%`
                  }"
                >
                  {{ hour }}
                </span>
              </div>
            </div>

            <div
              v-for="room in rooms"
              :key="room.id"
              class="eam-calendar-row"
            >
              <div class="eam-calendar-room">
                <strong>{{ room.name }}</strong>
                <span>{{ room.buildingName }} {{ room.floorName }} · {{ room.capacity }} 人</span>
              </div>
              <div class="eam-calendar-track">
                <div
                  v-for="booking in bookings.filter(item => item.roomId === room.id)"
                  :key="booking.id"
                  class="eam-booking-block"
                  :class="[
                    `is-${bookingTone(booking)}`,
                    { 'is-conflict': conflictIds().has(booking.id), 'is-selected': selectedId === booking.id }
                  ]"
                  :style="bookingCalendarStyle(booking)"
                  role="button"
                  tabindex="0"
                  :title="`${booking.title} ${booking.startTime}-${booking.endTime}`"
                  @click="pick(booking)"
                  @keydown.enter="pick(booking)"
                >
                  <span class="eam-booking-time">{{ booking.startTime }}–{{ booking.endTime }}</span>
                  <span class="eam-booking-title">{{ booking.title }}</span>
                </div>
              </div>
            </div>
          </div>

          <div class="eam-calendar-legend">
            <span><i class="swatch ok"></i>已确认</span>
            <span><i class="swatch warn"></i>待确认</span>
            <span><i class="swatch danger"></i>时段冲突</span>
            <span class="eam-muted">点击预约块查看详情与组织人</span>
          </div>
        </template>
      </div>
    </section>

    <section v-if="selected" class="eam-card">
      <header class="eam-card-head">
        <h2>{{ selected.title }}</h2>
        <div style="display: flex; align-items: center; gap: 8px;">
          <StatusBadge :label="BOOKING_STATUS_MAP[selected.status]?.label" :tone="bookingTone(selected)" />
          <button
            v-if="selected.status !== 'CANCELLED'"
            class="eam-btn small danger"
            type="button"
            :disabled="!canCancel(selected)"
            :title="writeState?.allowed ? '取消预约' : writeState?.reason"
            @click="emit('cancel', selected)"
          >
            取消预约
          </button>
          <button class="eam-dialog-close" type="button" aria-label="收起" @click="selectedId = ''">×</button>
        </div>
      </header>
      <div class="eam-card-body">
        <div class="eam-kv">
          <div class="eam-kv-item">
            <span class="eam-kv-label">会议室</span>
            <span class="eam-kv-value">{{ selected.roomName }}</span>
          </div>
          <div class="eam-kv-item">
            <span class="eam-kv-label">时间</span>
            <span class="eam-kv-value">{{ dateText(selected.date) }} {{ selected.startTime }}–{{ selected.endTime }}</span>
          </div>
          <div class="eam-kv-item">
            <span class="eam-kv-label">组织人</span>
            <span class="eam-kv-value">{{ selected.organizer || '—' }} · {{ selected.department || '—' }}</span>
          </div>
          <div class="eam-kv-item">
            <span class="eam-kv-label">参会人数</span>
            <span class="eam-kv-value">{{ selected.attendees }} 人</span>
          </div>
          <div class="eam-kv-item">
            <span class="eam-kv-label">备注</span>
            <span class="eam-kv-value">{{ selected.remark || '—' }}</span>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>
