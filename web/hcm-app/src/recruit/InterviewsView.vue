<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  INTERVIEW_RESULTS,
  INTERVIEW_TYPES,
  interviewResultMeta,
  interviewStatusMeta,
  interviewTypeLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed', 'open-candidate'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const statusFilter = ref('ALL')
const candidates = ref([])
const formOpen = ref(false)
const form = reactive({
  candidateId: '',
  round: 1,
  type: 'TECH',
  scheduledAt: '',
  duration: 60,
  interviewer: '',
  location: '飞书会议'
})
const formError = ref('')
const submitting = ref(false)
const feedbackId = ref('')
const feedback = reactive({ score: 4, result: 'PASS', strengths: '', concerns: '', conclusion: '' })
const feedbackError = ref('')
const feedbackBusy = ref(false)
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const [result, candidatePage] = await Promise.all([
      props.client.interviews({ status: statusFilter.value }),
      candidates.value.length ? Promise.resolve(null) : props.client.candidates({ size: 100 })
    ])
    data.items = (result?.items || []).slice().sort((a, b) => (a.scheduledAt > b.scheduledAt ? 1 : -1))
    data.summary = result?.summary || {}
    if (candidatePage) {
      candidates.value = candidatePage?.items || []
    }
  } catch (e) {
    data.error = e.message || '面试安排加载失败'
  } finally {
    data.loading = false
  }
}

function openForm() {
  formOpen.value = true
  formError.value = ''
  if (!form.scheduledAt) {
    const next = new Date()
    next.setDate(next.getDate() + 2)
    next.setHours(14, 0, 0, 0)
    form.scheduledAt = `${next.getFullYear()}-${String(next.getMonth() + 1).padStart(2, '0')}-${String(next.getDate()).padStart(2, '0')}T14:00`
  }
}

async function schedule() {
  formError.value = ''
  if (!form.candidateId) {
    formError.value = '请选择候选人'
    return
  }
  if (!form.interviewer.trim()) {
    formError.value = '请填写面试官'
    return
  }
  if (!form.scheduledAt) {
    formError.value = '请选择面试时间'
    return
  }
  submitting.value = true
  try {
    await props.client.scheduleInterview({
      ...form,
      scheduledAt: form.scheduledAt.replace('T', ' '),
      duration: Number(form.duration)
    })
    flash('面试安排已创建')
    formOpen.value = false
    form.candidateId = ''
    form.interviewer = ''
    await load()
    emit('changed')
  } catch (e) {
    formError.value = e.message || '面试安排创建失败'
  } finally {
    submitting.value = false
  }
}

function openFeedback(item) {
  feedbackId.value = item.id
  feedbackError.value = ''
  feedback.score = 4
  feedback.result = 'PASS'
  feedback.strengths = ''
  feedback.concerns = ''
  feedback.conclusion = ''
}

async function submitFeedback() {
  feedbackError.value = ''
  if (!feedback.conclusion.trim()) {
    feedbackError.value = '请填写面试结论'
    return
  }
  feedbackBusy.value = true
  try {
    await props.client.submitInterviewFeedback(feedbackId.value, { ...feedback })
    flash('面试反馈已提交')
    feedbackId.value = ''
    await load()
    emit('changed')
  } catch (e) {
    feedbackError.value = e.message || '面试反馈提交失败'
  } finally {
    feedbackBusy.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-interviews">
    <section class="hcm-kpi-row">
      <div class="hcm-kpi">
        <span>待面试</span>
        <b>{{ data.summary.scheduled || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已完成</span>
        <b>{{ data.summary.completed || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>待反馈</span>
        <b>{{ data.summary.pendingFeedback || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>面试总数</span>
        <b>{{ data.items.length }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>面试状态</span>
          <select v-model="statusFilter" aria-label="按面试状态筛选" @change="load">
            <option value="ALL">全部</option>
            <option value="SCHEDULED">待面试</option>
            <option value="COMPLETED">已完成</option>
            <option value="CANCELED">已取消</option>
          </select>
        </label>
        <button class="hcm-btn primary" type="button" :disabled="!canWrite" :title="canWrite ? '' : '缺少 hcm:recruit:write 权限'" @click="openForm">
          安排面试
        </button>
      </div>
      <p v-if="!canWrite" class="hcm-perm-hint">面试安排与反馈已禁用：缺少 <code>hcm:recruit:write</code> 权限。</p>
    </section>

    <section v-if="formOpen" class="hcm-card hcm-inline-form">
      <div class="hcm-card-head">
        <h3>安排面试</h3>
        <button class="hcm-btn small ghost" type="button" @click="formOpen = false">收起</button>
      </div>
      <div class="hcm-form-grid">
        <label class="hcm-field">
          <span>候选人 *</span>
          <select v-model="form.candidateId">
            <option value="">请选择候选人</option>
            <option v-for="item in candidates" :key="item.id" :value="item.id">{{ item.name }} · {{ item.requisitionTitle }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>面试轮次</span>
          <input v-model.number="form.round" type="number" min="1" />
        </label>
        <label class="hcm-field">
          <span>面试类型</span>
          <select v-model="form.type">
            <option v-for="item in INTERVIEW_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>面试时间 *</span>
          <input v-model="form.scheduledAt" type="datetime-local" />
        </label>
        <label class="hcm-field">
          <span>时长（分钟）</span>
          <input v-model.number="form.duration" type="number" min="15" step="15" />
        </label>
        <label class="hcm-field">
          <span>面试官 *</span>
          <input v-model="form.interviewer" type="text" placeholder="如：王敏" />
        </label>
        <label class="hcm-field">
          <span>面试地点</span>
          <input v-model="form.location" type="text" placeholder="如：飞书会议 / 上海总部 12F" />
        </label>
      </div>
      <p v-if="formError" class="hcm-form-error">{{ formError }}</p>
      <div class="hcm-inline-actions">
        <button class="hcm-btn ghost" type="button" @click="formOpen = false">取消</button>
        <button class="hcm-btn primary" type="button" :disabled="submitting" @click="schedule">
          {{ submitting ? '提交中…' : '创建面试安排' }}
        </button>
      </div>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载面试安排…" />
    <StatusState v-else-if="data.error" state="error" title="面试安排加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无面试安排" description="可先在候选人管道中推进候选人，再安排面试。" />

    <div v-else class="hcm-interview-grid">
      <article v-for="item in data.items" :key="item.id" class="hcm-card hcm-interview-card wide-card">
        <header class="hcm-interview-head">
          <div>
            <h4>{{ item.candidateName }} · 第 {{ item.round }} 轮{{ interviewTypeLabel(item.type) }}</h4>
            <p class="hcm-muted">
              {{ item.scheduledAt }} · {{ item.duration }} 分钟 · {{ item.interviewer }} · {{ item.location }}
            </p>
          </div>
          <div class="hcm-interview-badges">
            <span class="hcm-badge" :class="`tone-${interviewStatusMeta(item.status).tone}`">{{ interviewStatusMeta(item.status).label }}</span>
            <span v-if="item.status === 'COMPLETED'" class="hcm-badge" :class="`tone-${interviewResultMeta(item.result).tone}`">{{ interviewResultMeta(item.result).label }}</span>
          </div>
        </header>

        <p class="hcm-muted hcm-cell-sub">应聘：{{ item.requisitionTitle }}</p>
        <button class="hcm-btn small ghost" type="button" @click="emit('open-candidate', item.candidateId)">查看候选人</button>

        <div v-if="item.feedback" class="hcm-feedback">
          <p><b>评分 {{ item.feedback.score }}</b><span class="hcm-muted"> · {{ item.feedback.interviewer }}</span></p>
          <p><span class="hcm-muted">亮点：</span>{{ item.feedback.strengths || '—' }}</p>
          <p><span class="hcm-muted">顾虑：</span>{{ item.feedback.concerns || '—' }}</p>
          <p><span class="hcm-muted">结论：</span>{{ item.feedback.conclusion }}</p>
        </div>
        <template v-else>
          <p v-if="item.status === 'SCHEDULED'" class="hcm-muted hcm-cell-sub">面试完成后请及时提交反馈。</p>
          <button
            v-if="canWrite && item.status === 'SCHEDULED'"
            class="hcm-btn small"
            type="button"
            @click="openFeedback(item)"
          >
            填写面试反馈
          </button>
        </template>

        <div v-if="feedbackId === item.id" class="hcm-inline-form">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>评分（1-5）</span>
              <input v-model.number="feedback.score" type="number" min="1" max="5" step="0.5" />
            </label>
            <label class="hcm-field">
              <span>结论</span>
              <select v-model="feedback.result">
                <option v-for="option in INTERVIEW_RESULTS" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
            </label>
          </div>
          <label class="hcm-field" style="margin-top: 10px;">
            <span>亮点</span>
            <textarea v-model="feedback.strengths" rows="2"></textarea>
          </label>
          <label class="hcm-field" style="margin-top: 10px;">
            <span>顾虑</span>
            <textarea v-model="feedback.concerns" rows="2"></textarea>
          </label>
          <label class="hcm-field" style="margin-top: 10px;">
            <span>结论说明 *</span>
            <textarea v-model="feedback.conclusion" rows="2"></textarea>
          </label>
          <p v-if="feedbackError" class="hcm-form-error">{{ feedbackError }}</p>
          <div class="hcm-inline-actions">
            <button class="hcm-btn ghost" type="button" @click="feedbackId = ''">取消</button>
            <button class="hcm-btn primary" type="button" :disabled="feedbackBusy" @click="submitFeedback">提交反馈</button>
          </div>
        </div>
      </article>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
