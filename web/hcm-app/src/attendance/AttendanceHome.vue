<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { attendanceStatusMeta } from './constants'
import { formatMinutes } from './utils'

const props = defineProps({
  client: { type: Object, required: true },
  canClock: { type: Boolean, default: false }
})

const emit = defineEmits(['navigate'])

const today = ref(null)
const loading = ref(true)
const error = ref('')
const busy = ref(false)
const result = ref(null)
const remark = ref('')
const manualLocation = ref('')

const geo = reactive({
  state: 'idle',
  message: '尚未获取定位',
  latitude: null,
  longitude: null,
  accuracy: null
})

const statusMeta = computed(() => attendanceStatusMeta(today.value?.status))
const weekPresent = computed(() =>
  (today.value?.week || []).filter(item => ['NORMAL', 'LATE', 'EARLY', 'OVERTIME', 'WORKING'].includes(item.status)).length
)
const locationOptions = computed(() => today.value?.location?.options || [])

function fallbackToManual(message) {
  geo.state = 'denied'
  geo.message = message
  if (!manualLocation.value && locationOptions.value.length) {
    manualLocation.value = locationOptions.value[0]
  }
}

function locate() {
  if (typeof navigator === 'undefined' || !navigator.geolocation) {
    fallbackToManual('当前浏览器不支持定位，请手工选择打卡地点后打卡')
    return
  }
  geo.state = 'locating'
  geo.message = '正在获取定位…'
  navigator.geolocation.getCurrentPosition(
    position => {
      geo.state = 'ok'
      geo.latitude = position.coords.latitude
      geo.longitude = position.coords.longitude
      geo.accuracy = position.coords.accuracy
      const accuracy = Math.round(Number(position.coords.accuracy) || 0)
      geo.message = `定位成功，精度约 ${accuracy} 米${today.value?.location?.address ? ` · ${today.value.location.address}` : ''}`
    },
    failure => {
      const reason = failure?.code === 1 ? '定位权限被拒绝' : '无法获取当前位置'
      fallbackToManual(`${reason}，请手工选择打卡地点后打卡`)
    },
    { enableHighAccuracy: true, timeout: 8000, maximumAge: 60000 }
  )
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    today.value = await props.client.attendanceToday()
    if (props.canClock) {
      locate()
    }
  } catch (e) {
    error.value = e.message || '今日考勤加载失败'
  } finally {
    loading.value = false
  }
}

async function clock(type) {
  if (!props.canClock || busy.value) {
    return
  }
  const usingGps = geo.state === 'ok' && geo.latitude !== null && geo.longitude !== null
  if (!usingGps && !manualLocation.value) {
    fallbackToManual('未获取到定位，请先手工选择打卡地点')
    result.value = { tone: 'danger', text: '请选择打卡地点后再提交打卡' }
    return
  }
  busy.value = true
  result.value = null
  try {
    const response = await props.client.clockAttendance({
      type,
      location: usingGps
        ? {
            source: 'GPS',
            latitude: geo.latitude,
            longitude: geo.longitude,
            accuracy: geo.accuracy,
            address: manualLocation.value || today.value?.location?.address || ''
          }
        : { source: 'MANUAL', address: manualLocation.value },
      remark: remark.value
    })
    result.value = {
      tone: 'ok',
      text: `${response?.message || '打卡成功'}${usingGps ? ' · 定位打卡' : ' · 手工地点'}`
    }
    remark.value = ''
    await load()
  } catch (e) {
    result.value = { tone: 'danger', text: e.message || '打卡失败，请稍后重试' }
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="att-home">
    <StatusState v-if="loading" state="loading" title="正在加载今日考勤…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="今日考勤加载失败"
      :description="error"
      @retry="load"
    />
    <template v-else-if="today">
      <section class="att-hero">
        <div class="att-hero-head">
          <div>
            <p class="att-hero-date">{{ today.date }} · {{ today.weekday }}</p>
            <h3>{{ today.shift.name }}</h3>
            <p class="att-hero-sub">
              {{ today.shift.startTime }} - {{ today.shift.endTime }} · 休息 {{ today.shift.breakMinutes }} 分钟 ·
              {{ today.shift.locations?.[0] || '—' }}
            </p>
          </div>
          <span class="hcm-badge" :class="`tone-${statusMeta.tone}`">{{ today.statusLabel }}</span>
        </div>

        <div class="att-clock-grid">
          <div class="att-clock-tile" :class="{ done: Boolean(today.clock.inAt) }">
            <span>上班打卡</span>
            <b>{{ today.clock.inAt || '--:--' }}</b>
            <small>{{ today.clock.inAt ? today.clock.inLocation || '已记录' : '未打卡' }}</small>
          </div>
          <div class="att-clock-tile" :class="{ done: Boolean(today.clock.outAt) }">
            <span>下班打卡</span>
            <b>{{ today.clock.outAt || '--:--' }}</b>
            <small>{{ today.clock.outAt ? today.clock.outLocation || '已记录' : '未打卡' }}</small>
          </div>
        </div>

        <div class="att-clock-actions">
          <button
            class="att-clock-btn is-in"
            type="button"
            :disabled="!canClock || busy || Boolean(today.clock.inAt)"
            @click="clock('IN')"
          >
            上班打卡
          </button>
          <button
            class="att-clock-btn is-out"
            type="button"
            :disabled="!canClock || busy || !today.clock.inAt || Boolean(today.clock.outAt)"
            @click="clock('OUT')"
          >
            下班打卡
          </button>
        </div>
        <p v-if="!canClock" class="att-tip">当前角色缺少 <code>att:clock</code> 权限，仅可查看考勤数据。</p>

        <div class="att-geo" :class="`is-${geo.state}`">
          <span class="att-geo-dot" aria-hidden="true"></span>
          <span class="att-geo-text">{{ geo.message }}</span>
          <button
            v-if="geo.state === 'denied' || geo.state === 'ok'"
            class="hcm-btn small ghost"
            type="button"
            @click="locate"
          >
            重新定位
          </button>
        </div>

        <div v-if="geo.state === 'denied'" class="att-manual">
          <label class="hcm-field">
            <span>打卡地点</span>
            <select v-model="manualLocation" aria-label="手工选择打卡地点">
              <option value="">请选择打卡地点</option>
              <option v-for="item in locationOptions" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="hcm-field">
            <span>备注</span>
            <input v-model="remark" type="text" aria-label="打卡备注" placeholder="如：客户现场、电梯无信号" />
          </label>
        </div>

        <p v-if="result" class="att-result" :class="`tone-${result.tone}`" role="status">{{ result.text }}</p>
        <p class="att-notice">{{ today.notice }}</p>
      </section>

      <section class="att-metrics">
        <div class="att-stat">
          <span>今日工时</span>
          <b>{{ formatMinutes(today.summary.workMinutes) }}</b>
        </div>
        <div class="att-stat">
          <span>迟到</span>
          <b :class="{ warn: today.summary.lateMinutes > 0 }">{{ today.summary.lateMinutes }} 分钟</b>
        </div>
        <div class="att-stat">
          <span>早退</span>
          <b :class="{ warn: today.summary.earlyMinutes > 0 }">{{ today.summary.earlyMinutes }} 分钟</b>
        </div>
        <div class="att-stat">
          <span>本周出勤</span>
          <b>{{ weekPresent }}/{{ today.week.length }} 天</b>
        </div>
      </section>

      <section class="hcm-card">
        <div class="hcm-card-head">
          <h3>本周考勤</h3>
          <span class="hcm-muted">迟到、早退与缺卡会同步到我的考勤</span>
        </div>
        <ol class="att-week">
          <li v-for="day in today.week" :key="day.date" class="att-week-day" :class="`is-${day.status.toLowerCase()}`">
            <span>{{ day.label }}</span>
            <i aria-hidden="true"></i>
            <small>{{ day.clockIn || day.statusLabel }}</small>
          </li>
        </ol>
      </section>

      <section class="hcm-card">
        <div class="hcm-card-head">
          <h3>快捷操作</h3>
          <span class="hcm-muted">请假、加班与异常申诉统一入口</span>
        </div>
        <div class="att-quick">
          <button class="hcm-btn ghost" type="button" @click="emit('navigate', 'mine')">查看我的考勤</button>
          <button class="hcm-btn ghost" type="button" @click="emit('navigate', 'requests')">发起请假 / 加班 / 调休</button>
          <button class="hcm-btn ghost" type="button" @click="emit('navigate', 'exceptions')">提交异常申诉</button>
        </div>
      </section>
    </template>
  </div>
</template>
