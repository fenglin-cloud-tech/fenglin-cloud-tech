<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { CHECKIN_STATUSES, checkinStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const sessions = ref([])
const filters = reactive({ status: 'ALL', sessionId: 'ALL' })
const busyId = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)
const attendanceRate = computed(() => {
  const total = data.summary.total || 0
  if (!total) {
    return 0
  }
  return Math.round(((data.summary.signed + data.summary.late) / total) * 100)
})

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingCheckins({
      status: filters.status,
      sessionId: filters.sessionId === 'ALL' ? '' : filters.sessionId
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '签到记录加载失败'
  } finally {
    data.loading = false
  }
}

async function loadSessions() {
  try {
    const result = await props.client.trainingSessions({})
    sessions.value = result?.items || []
  } catch {
    sessions.value = []
  }
}

async function checkin(row) {
  if (!props.canWrite || busyId.value) {
    return
  }
  busyId.value = row.id
  try {
    await props.client.checkinTrainingRoster(row.id, {
      method: '手动补录',
      hours: row.hours || 4
    })
    flash(`已为「${row.employeeName}」补录签到`)
    emit('changed', '签到已补录')
    await load()
  } catch (e) {
    flash(e.message || '签到失败')
  } finally {
    busyId.value = ''
  }
}

onMounted(() => {
  load()
  loadSessions()
})
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-checkins">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>应到人数</span>
        <b>{{ data.summary.total || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已签到</span>
        <b>{{ data.summary.signed || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>迟到</span>
        <b>{{ data.summary.late || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>缺勤</span>
        <b>{{ data.summary.absent || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>累计学时</span>
        <b>{{ data.summary.hours || 0 }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>班次</span>
          <select v-model="filters.sessionId" aria-label="按班次筛选签到" @change="load">
            <option value="ALL">全部班次</option>
            <option v-for="item in sessions" :key="item.id" :value="item.id">
              {{ item.startAt.slice(5, 10) }} · {{ item.courseTitle }}
            </option>
          </select>
        </label>
        <label class="hcm-field">
          <span>签到状态</span>
          <select v-model="filters.status" aria-label="按签到状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in CHECKIN_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <span class="hcm-badge tone-info">出勤率 {{ attendanceRate }}%</span>
        <button class="hcm-btn small" type="button" @click="load">刷新</button>
      </div>
    </section>
    <p v-if="!canWrite" class="hcm-perm-hint">签到补录已禁用：缺少 <code>hcm:training:write</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载签到与学时…" />
    <StatusState v-else-if="data.error" state="error" title="签到记录加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无签到记录" description="开课后学员扫码签到，或由培训管理员手动补录。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>学员</th>
            <th>班次</th>
            <th>签到时间</th>
            <th>方式</th>
            <th class="right">学时</th>
            <th>状态</th>
            <th>核验</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in data.items" :key="row.id">
            <td>
              <p class="hcm-cell-main">{{ row.employeeName }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ row.departmentName }}</p>
            </td>
            <td>
              <p class="hcm-cell-main">{{ row.sessionName }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ row.courseTitle }}</p>
            </td>
            <td>{{ row.checkinAt || '—' }}</td>
            <td>{{ row.method || '—' }}</td>
            <td class="right">{{ row.hours }}</td>
            <td>
              <span class="hcm-badge" :class="`tone-${checkinStatusMeta(row.status).tone}`">
                {{ checkinStatusMeta(row.status).label }}
              </span>
            </td>
            <td>{{ row.verified ? '已核验' : '待核验' }}</td>
            <td>
              <button
                v-if="['PENDING', 'ABSENT'].includes(row.status)"
                class="hcm-btn small ghost"
                type="button"
                :disabled="!canWrite || busyId === row.id"
                :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
                @click="checkin(row)"
              >
                补录签到
              </button>
              <span v-else class="hcm-muted hcm-cell-sub">已完成</span>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
