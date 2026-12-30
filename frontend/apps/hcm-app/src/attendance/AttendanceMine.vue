<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { attendanceStatusMeta } from './constants'
import {
  WEEKDAY_LABELS,
  buildCalendarWeeks,
  formatHours,
  monthKey,
  monthLabel,
  shiftMonth,
  todayKey
} from './utils'

const props = defineProps({
  client: { type: Object, required: true }
})

const month = ref(monthKey())
const currentMonth = monthKey()
const calendar = reactive({ days: [], summary: null })
const records = reactive({ items: [], total: 0, summary: null })
const loading = ref(true)
const error = ref('')
const selectedDate = ref(todayKey())

const weeks = computed(() => buildCalendarWeeks(calendar.days, month.value))
const selectedDay = computed(() => calendar.days.find(item => item.date === selectedDate.value) || null)
const selectedRecord = computed(() => records.items.find(item => item.date === selectedDate.value) || null)
const nextDisabled = computed(() => month.value >= currentMonth)

function cellClass(day) {
  return [
    `is-${String(day.status || 'planned').toLowerCase()}`,
    {
      'is-today': day.isToday,
      'is-selected': day.date === selectedDate.value,
      'is-weekend': day.isWeekend
    }
  ]
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [calendarData, recordsData] = await Promise.all([
      props.client.attendanceCalendar({ month: month.value }),
      props.client.attendanceRecords({ month: month.value, page: 1, size: 31 })
    ])
    calendar.days = calendarData?.days || []
    calendar.summary = calendarData?.summary || null
    records.items = recordsData?.items || []
    records.total = recordsData?.total || 0
    records.summary = recordsData?.summary || null
    if (!calendar.days.some(item => item.date === selectedDate.value)) {
      selectedDate.value = calendar.days.find(item => item.isToday)?.date || calendar.days[0]?.date || ''
    }
  } catch (e) {
    error.value = e.message || '我的考勤加载失败'
  } finally {
    loading.value = false
  }
}

function changeMonth(delta) {
  const next = shiftMonth(month.value, delta)
  if (next > currentMonth) {
    return
  }
  month.value = next
  load()
}

onMounted(load)
</script>

<template>
  <div class="att-mine">
    <StatusState v-if="loading" state="loading" title="正在加载考勤月历…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="我的考勤加载失败"
      :description="error"
      @retry="load"
    />
    <template v-else>
      <section class="att-metrics">
        <div class="att-stat">
          <span>出勤率</span>
          <b>{{ records.summary?.attendanceRate ?? 0 }}%</b>
        </div>
        <div class="att-stat">
          <span>迟到</span>
          <b>{{ records.summary?.lateCount ?? 0 }} 次</b>
        </div>
        <div class="att-stat">
          <span>早退</span>
          <b>{{ records.summary?.earlyCount ?? 0 }} 次</b>
        </div>
        <div class="att-stat">
          <span>缺卡 / 请假</span>
          <b>{{ records.summary?.missingCount ?? 0 }} / {{ records.summary?.leaveDays ?? 0 }} 天</b>
        </div>
      </section>

      <div class="att-month-bar">
        <button class="hcm-btn small" type="button" aria-label="上一月" @click="changeMonth(-1)">上一月</button>
        <strong>{{ monthLabel(month) }}</strong>
        <button class="hcm-btn small" type="button" aria-label="下一月" :disabled="nextDisabled" @click="changeMonth(1)">
          下一月
        </button>
      </div>

      <div class="att-mine-grid">
        <section class="hcm-card att-calendar-card">
          <div class="hcm-card-head">
            <h3>考勤月历</h3>
            <span class="hcm-muted">点击日期查看当天记录</span>
          </div>
          <div class="att-calendar-head" aria-hidden="true">
            <span v-for="label in WEEKDAY_LABELS" :key="label">{{ label }}</span>
          </div>
          <div class="att-calendar">
            <div v-for="(week, index) in weeks" :key="index" class="att-calendar-week">
              <div v-for="(day, cell) in week" :key="cell" class="att-calendar-cell">
                <button
                  v-if="day"
                  class="att-day"
                  :class="cellClass(day)"
                  type="button"
                  :aria-label="`${day.date} ${day.weekday} ${day.statusLabel}`"
                  @click="selectedDate = day.date"
                >
                  <span class="att-day-num">{{ day.day }}</span>
                  <span class="att-day-dot" aria-hidden="true"></span>
                  <small v-if="day.clockIn">{{ day.clockIn }}</small>
                </button>
              </div>
            </div>
          </div>
          <div class="att-legend">
            <span><i class="is-normal"></i>正常</span>
            <span><i class="is-late"></i>迟到</span>
            <span><i class="is-early"></i>早退</span>
            <span><i class="is-missing"></i>缺卡</span>
            <span><i class="is-leave"></i>请假</span>
            <span><i class="is-rest"></i>休息</span>
          </div>
        </section>

        <section class="hcm-card att-day-card">
          <div class="hcm-card-head">
            <h3>{{ selectedDay ? `${selectedDay.date} ${selectedDay.weekday}` : '当日记录' }}</h3>
            <span
              v-if="selectedDay"
              class="hcm-badge"
              :class="`tone-${attendanceStatusMeta(selectedDay.status).tone}`"
            >
              {{ attendanceStatusMeta(selectedDay.status).label }}
            </span>
          </div>
          <dl v-if="selectedDay" class="hcm-kv att-day-kv">
            <dt>上班</dt>
            <dd>{{ selectedDay.clockIn || '—' }}</dd>
            <dt>下班</dt>
            <dd>{{ selectedDay.clockOut || '—' }}</dd>
            <dt>工时</dt>
            <dd>{{ formatHours(selectedDay.workHours) }}</dd>
            <dt>迟到 / 早退</dt>
            <dd>{{ selectedDay.lateMinutes }} / {{ selectedDay.earlyMinutes }} 分钟</dd>
            <dt>加班</dt>
            <dd>{{ formatHours(selectedDay.overtimeHours) }}</dd>
            <dt>请假类型</dt>
            <dd>{{ selectedDay.leaveType ? selectedRecord?.leaveType || selectedDay.leaveType : '—' }}</dd>
            <dt>异常</dt>
            <dd>
              <span v-if="selectedDay.missingOut" class="att-flag is-danger">下班缺卡</span>
              <span v-else-if="selectedDay.lateMinutes" class="att-flag is-warn">迟到</span>
              <span v-else-if="selectedDay.earlyMinutes" class="att-flag is-warn">早退</span>
              <span v-else class="hcm-muted">无</span>
            </dd>
          </dl>
          <p v-else class="hcm-muted">请选择日期查看考勤详情。</p>
        </section>
      </div>

      <section class="hcm-card hcm-list-card">
        <div class="hcm-card-head">
          <h3>考勤记录</h3>
          <span class="hcm-muted">共 {{ records.total }} 条 · {{ monthLabel(month) }}</span>
        </div>
        <StatusState
          v-if="!records.items.length"
          state="empty"
          title="本月暂无考勤记录"
          description="完成一次打卡或排班后，记录会显示在这里。"
        />
        <div v-else class="hcm-table-wrap">
          <table class="hcm-table att-records-table">
            <thead>
              <tr>
                <th>日期</th>
                <th>班次</th>
                <th>上班</th>
                <th>下班</th>
                <th>工时</th>
                <th>迟到 / 早退</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in records.items" :key="item.id">
                <td :data-label="'日期'">
                  <div class="hcm-cell-main">{{ item.date }}</div>
                  <div class="hcm-cell-sub hcm-muted">{{ item.weekday }}</div>
                </td>
                <td :data-label="'班次'">{{ item.shiftName }}</td>
                <td :data-label="'上班'">{{ item.clockIn || '—' }}</td>
                <td :data-label="'下班'">{{ item.clockOut || '—' }}</td>
                <td :data-label="'工时'">{{ formatHours(item.workHours) }}</td>
                <td :data-label="'迟到 / 早退'">
                  <span v-if="item.lateMinutes" class="att-flag is-warn">迟到 {{ item.lateMinutes }} 分</span>
                  <span v-else-if="item.earlyMinutes" class="att-flag is-warn">早退 {{ item.earlyMinutes }} 分</span>
                  <span v-else class="hcm-muted">—</span>
                </td>
                <td :data-label="'状态'">
                  <span class="hcm-badge" :class="`tone-${attendanceStatusMeta(item.status).tone}`">
                    {{ item.statusLabel || attendanceStatusMeta(item.status).label }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
