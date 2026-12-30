<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import { ENROLLMENT_STATUSES, enrollmentStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canApprove: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ status: 'ALL', mine: false })
const courses = ref([])
const sessions = ref([])
const editor = reactive({ open: false, values: null, error: '', busy: false })
const review = reactive({ open: false, target: null, comment: '', error: '', busy: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)
const courseSessions = computed(() =>
  sessions.value.filter(item => item.courseId === editor.values?.courseId && item.status !== 'CANCELED')
)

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
    const result = await props.client.trainingEnrollments({
      status: filters.status,
      mine: filters.mine ? '1' : ''
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '报名记录加载失败'
  } finally {
    data.loading = false
  }
}

async function loadOptions() {
  try {
    const [coursePage, sessionPage] = await Promise.all([
      props.client.trainingCourses({ status: 'PUBLISHED' }),
      props.client.trainingSessions({})
    ])
    courses.value = coursePage?.items || []
    sessions.value = sessionPage?.items || []
  } catch {
    courses.value = []
    sessions.value = []
  }
}

function openCreate() {
  editor.values = {
    courseId: courses.value[0]?.id || '',
    sessionId: '',
    type: 'SELF'
  }
  editor.error = ''
  editor.open = true
}

watch(() => editor.values?.courseId, () => {
  if (editor.values?.sessionId
    && !courseSessions.value.some(item => item.id === editor.values.sessionId)) {
    editor.values.sessionId = ''
  }
})

async function save() {
  editor.error = ''
  if (!editor.values.courseId) {
    editor.error = '请选择要报名的课程'
    return
  }
  editor.busy = true
  try {
    await props.client.createTrainingEnrollment({
      courseId: editor.values.courseId,
      sessionId: editor.values.sessionId || '',
      type: 'SELF'
    })
    editor.open = false
    flash('报名已提交，等待培训管理员审批')
    emit('changed', '报名已提交')
    await load()
  } catch (e) {
    editor.error = e.message || '报名提交失败'
  } finally {
    editor.busy = false
  }
}

function openReview(item) {
  review.target = item
  review.comment = ''
  review.error = ''
  review.open = true
}

async function decide(approve) {
  review.error = ''
  if (!approve && !review.comment.trim()) {
    review.error = '请填写驳回原因'
    return
  }
  review.busy = true
  try {
    if (approve) {
      await props.client.approveTrainingEnrollment(review.target.id, {
        comment: review.comment.trim() || '报名信息符合课程要求，已通过。'
      })
      flash(`「${review.target.employeeName}」的报名已通过`)
    } else {
      await props.client.rejectTrainingEnrollment(review.target.id, {
        comment: review.comment.trim()
      })
      flash(`「${review.target.employeeName}」的报名已驳回`)
    }
    review.open = false
    emit('changed', approve ? '报名已通过' : '报名已驳回')
    await load()
  } catch (e) {
    review.error = e.message || '报名审批失败'
  } finally {
    review.busy = false
  }
}

onMounted(() => {
  load()
  loadOptions()
})
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-enrollments">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>报名总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>待审批</span>
        <b>{{ data.summary.pending || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已通过</span>
        <b>{{ data.summary.approved || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已完成</span>
        <b>{{ data.summary.completed || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已驳回</span>
        <b>{{ data.summary.rejected || 0 }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>报名状态</span>
          <select v-model="filters.status" aria-label="按报名状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in ENROLLMENT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-checkbox hcm-training-checkbox">
          <input v-model="filters.mine" type="checkbox" @change="load" />
          <span>只看我的报名</span>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small" type="button" @click="load">刷新</button>
        <button class="hcm-btn small primary" type="button" @click="openCreate">报名课程</button>
      </div>
    </section>
    <p v-if="!canApprove" class="hcm-perm-hint">报名审批已禁用：缺少 <code>hcm:training:publish</code> 权限，仍可提交本人报名。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载报名记录…" />
    <StatusState v-else-if="data.error" state="error" title="报名记录加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无报名记录" description="选择课程提交报名，或等待培训管理员指派培训任务。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>学员</th>
            <th>课程</th>
            <th>班次</th>
            <th>来源</th>
            <th class="right">学时</th>
            <th>状态</th>
            <th>申请时间</th>
            <th>审批</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in data.items" :key="item.id">
            <td>
              <p class="hcm-cell-main">{{ item.employeeName }}</p>
              <p class="hcm-muted hcm-cell-sub">{{ item.departmentName }}</p>
            </td>
            <td>{{ item.courseTitle }}</td>
            <td>{{ item.sessionName }}</td>
            <td>{{ item.type === 'ASSIGNED' ? '指派' : '自主报名' }}</td>
            <td class="right">{{ item.creditHours }}</td>
            <td>
              <span class="hcm-badge" :class="`tone-${enrollmentStatusMeta(item.status).tone}`">
                {{ enrollmentStatusMeta(item.status).label }}
              </span>
            </td>
            <td>
              <p class="hcm-cell-main">{{ item.appliedAt }}</p>
              <p v-if="item.comment" class="hcm-muted hcm-cell-sub">{{ item.comment }}</p>
            </td>
            <td>
              <p class="hcm-muted hcm-cell-sub">{{ item.approverName || '待分配' }}</p>
              <button
                v-if="item.status === 'PENDING'"
                class="hcm-btn small ghost"
                type="button"
                :disabled="!canApprove"
                :title="canApprove ? '' : '缺少 hcm:training:publish 权限'"
                @click="openReview(item)"
              >
                审批
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="报名课程">
        <div class="hcm-modal-head">
          <div>
            <h3>报名课程</h3>
            <p class="hcm-modal-sub hcm-muted">报名提交后由培训管理员审批，审批通过后计入培训档案。</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field" style="grid-column: span 2;">
              <span>课程 *</span>
              <select v-model="editor.values.courseId" aria-label="选择报名课程">
                <option value="">请选择课程</option>
                <option v-for="item in courses" :key="item.id" :value="item.id">
                  {{ item.title }} · {{ item.durationHours }} 学时
                </option>
              </select>
            </label>
            <label class="hcm-field" style="grid-column: span 2;">
              <span>班次</span>
              <select v-model="editor.values.sessionId" aria-label="选择班次">
                <option value="">暂不选择（待排课）</option>
                <option v-for="item in courseSessions" :key="item.id" :value="item.id">
                  {{ item.startAt }} · {{ item.location }} · 余 {{ item.capacity - item.enrolled }} 席
                </option>
              </select>
            </label>
          </div>
          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '提交中…' : '提交报名' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="review.open" class="hcm-mask" @click.self="review.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="报名审批">
        <div class="hcm-modal-head">
          <div>
            <h3>报名审批</h3>
            <p class="hcm-modal-sub hcm-muted">{{ review.target?.employeeName }} · {{ review.target?.courseTitle }}</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="review.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <label class="hcm-field">
            <span>审批意见</span>
            <textarea v-model="review.comment" rows="3" placeholder="通过时可选填，驳回时必须填写原因" />
          </label>
          <p v-if="review.error" class="hcm-form-error">{{ review.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="review.open = false">取消</button>
          <button class="hcm-btn danger ghost" type="button" :disabled="review.busy" @click="decide(false)">驳回</button>
          <button class="hcm-btn primary" type="button" :disabled="review.busy" @click="decide(true)">审批通过</button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
