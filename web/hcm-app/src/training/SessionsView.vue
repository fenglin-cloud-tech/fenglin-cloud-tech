<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { SESSION_STATUSES, sessionStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const courses = ref([])
const filters = reactive({ status: 'ALL', courseId: 'ALL' })
const editor = reactive({ open: false, values: null, error: '', busy: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function seatRate(session) {
  if (!session.capacity) {
    return 0
  }
  return Math.min(100, Math.round((session.enrolled / session.capacity) * 100))
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingSessions({
      status: filters.status,
      courseId: filters.courseId === 'ALL' ? '' : filters.courseId
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '班次排课加载失败'
  } finally {
    data.loading = false
  }
}

async function loadCourses() {
  try {
    const result = await props.client.trainingCourses({})
    courses.value = result?.items || []
  } catch {
    courses.value = []
  }
}

function openCreate() {
  const now = new Date()
  const start = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}T09:00`
  const end = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}T12:00`
  editor.values = {
    courseId: courses.value[0]?.id || '',
    startAt: start,
    endAt: end,
    location: '',
    capacity: 30,
    note: ''
  }
  editor.error = ''
  editor.open = true
}

async function save() {
  editor.error = ''
  if (!editor.values.courseId) {
    editor.error = '请选择课程'
    return
  }
  if (!editor.values.startAt || !editor.values.endAt) {
    editor.error = '请填写开始与结束时间'
    return
  }
  if (editor.values.endAt <= editor.values.startAt) {
    editor.error = '结束时间需晚于开始时间'
    return
  }
  if (Number(editor.values.capacity) <= 0) {
    editor.error = '请填写大于 0 的班次人数上限'
    return
  }
  editor.busy = true
  try {
    const course = courses.value.find(item => item.id === editor.values.courseId)
    await props.client.createTrainingSession({
      ...editor.values,
      instructorName: course?.instructorName || '',
      capacity: Number(editor.values.capacity) || 0
    })
    editor.open = false
    flash('班次已创建，可在签到与学时中管理签到')
    emit('changed', '班次已创建')
    await load()
  } catch (e) {
    editor.error = e.message || '班次创建失败'
  } finally {
    editor.busy = false
  }
}

onMounted(() => {
  load()
  loadCourses()
})
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-sessions">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>班次总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>待开课</span>
        <b>{{ data.summary.planned || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>进行中</span>
        <b>{{ data.summary.ongoing || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已结束</span>
        <b>{{ data.summary.finished || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>座位占用</span>
        <b>{{ data.summary.enrolled || 0 }}/{{ data.summary.seats || 0 }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>班次状态</span>
          <select v-model="filters.status" aria-label="按班次状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in SESSION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>课程</span>
          <select v-model="filters.courseId" aria-label="按课程筛选班次" @change="load">
            <option value="ALL">全部课程</option>
            <option v-for="item in courses" :key="item.id" :value="item.id">{{ item.title }}</option>
          </select>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="filters.status = 'ALL'; filters.courseId = 'ALL'; load()">重置</button>
        <button class="hcm-btn small" type="button" @click="load">查询</button>
        <button
          class="hcm-btn small primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
          @click="openCreate"
        >
          新增班次
        </button>
      </div>
    </section>
    <p v-if="!canWrite" class="hcm-perm-hint">排课已禁用：缺少 <code>hcm:training:write</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载班次排课…" />
    <StatusState v-else-if="data.error" state="error" title="班次排课加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无班次" description="为已发布课程新增班次，学员报名后即可签到与记录学时。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>班次</th>
            <th>课程</th>
            <th>时间</th>
            <th>地点 / 形式</th>
            <th>讲师</th>
            <th class="right">报名 / 容量</th>
            <th>状态</th>
            <th>备注</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="session in data.items" :key="session.id">
            <td>
              <p class="hcm-cell-main">{{ session.code }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ session.startAt.slice(5, 10) }} 班次</p>
            </td>
            <td>{{ session.courseTitle }}</td>
            <td>
              <p class="hcm-cell-main">{{ session.startAt }}</p>
              <p class="hcm-muted hcm-cell-sub">至 {{ session.endAt }}</p>
            </td>
            <td>
              <p class="hcm-cell-main">{{ session.location }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ session.mode === 'LIVE' ? '线上直播' : '线下面授' }}</p>
            </td>
            <td>{{ session.instructorName }}</td>
            <td class="right">
              <p class="hcm-cell-main">{{ session.enrolled }} / {{ session.capacity }}</p>
              <div class="hcm-progress thin">
                <span :style="{ width: `${seatRate(session)}%` }"></span>
              </div>
            </td>
            <td>
              <span class="hcm-badge" :class="`tone-${sessionStatusMeta(session.status).tone}`">
                {{ sessionStatusMeta(session.status).label }}
              </span>
            </td>
            <td class="hcm-muted hcm-cell-sub">{{ session.note || '—' }}</td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="新增班次">
        <div class="hcm-modal-head">
          <div>
            <h3>新增班次</h3>
            <p class="hcm-modal-sub hcm-muted">班次创建后学员可报名，开课后在「签到与学时」中管理签到。</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field" style="grid-column: span 2;">
              <span>课程 *</span>
              <select v-model="editor.values.courseId" aria-label="选择课程">
                <option value="">请选择课程</option>
                <option v-for="item in courses" :key="item.id" :value="item.id">{{ item.title }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>开始时间 *</span>
              <input v-model="editor.values.startAt" type="datetime-local" />
            </label>
            <label class="hcm-field">
              <span>结束时间 *</span>
              <input v-model="editor.values.endAt" type="datetime-local" />
            </label>
            <label class="hcm-field">
              <span>地点 / 直播链接</span>
              <input v-model="editor.values.location" type="text" placeholder="如：上海总部 3F 培训室" />
            </label>
            <label class="hcm-field">
              <span>人数上限</span>
              <input v-model.number="editor.values.capacity" type="number" min="1" max="500" />
            </label>
            <label class="hcm-field" style="grid-column: span 2;">
              <span>备注</span>
              <textarea v-model="editor.values.note" rows="2" placeholder="签到要求、物料准备或直播说明" />
            </label>
          </div>
          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '保存中…' : '保存班次' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
