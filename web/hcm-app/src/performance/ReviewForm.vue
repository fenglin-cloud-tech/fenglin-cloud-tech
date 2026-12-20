<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  RESULT_GRADES,
  REVIEW_STATUSES,
  REVIEW_TYPES,
  SCORE_DIMENSIONS,
  reviewStatusMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  cycleId: { type: String, default: '' },
  cycles: { type: Array, default: () => [] },
  scope: { type: String, default: 'PERSONAL' },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed', 'cycle-change'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const typeFilter = ref('ALL')
const statusFilter = ref('ALL')
const selected = ref(null)
const form = reactive({
  scores: { performance: 0, capability: 0, values: 0 },
  overall: '',
  highlights: '',
  improvements: '',
  comment: ''
})
const formError = ref('')
const busy = ref('')
const toast = ref('')
let toastTimer = null

const typeTabs = computed(() => [{ key: 'ALL', label: '全部评价' }, ...REVIEW_TYPES])
const isSubmitted = computed(() => selected.value?.status === 'SUBMITTED')

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  if (!props.cycleId) {
    data.items = []
    data.loading = false
    return
  }
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.perfReviews({
      cycleId: props.cycleId,
      scope: props.scope,
      type: typeFilter.value,
      status: statusFilter.value
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
    if (selected.value) {
      const next = data.items.find(item => item.id === selected.value.id)
      if (next) {
        selectReview(next)
      }
    } else if (data.items.length) {
      selectReview(data.items.find(item => item.status !== 'SUBMITTED') || data.items[0])
    }
  } catch (e) {
    data.error = e.message || '评价任务加载失败'
  } finally {
    data.loading = false
  }
}

function selectReview(item) {
  selected.value = item
  form.scores = {
    performance: item.scores?.performance || 0,
    capability: item.scores?.capability || 0,
    values: item.scores?.values || 0
  }
  form.overall = item.overall || ''
  form.highlights = item.highlights || ''
  form.improvements = item.improvements || ''
  form.comment = item.comment || ''
  formError.value = ''
}

function validate() {
  formError.value = ''
  const values = [form.scores.performance, form.scores.capability, form.scores.values].map(Number)
  if (values.some(value => !(value >= 1 && value <= 5))) {
    formError.value = '业绩达成、专业能力与价值观评分均需在 1-5 分之间'
    return false
  }
  if (!form.overall) {
    formError.value = '请选择评价等级'
    return false
  }
  if (!form.highlights.trim()) {
    formError.value = '请填写主要业绩与亮点'
    return false
  }
  return true
}

async function saveDraft() {
  if (!selected.value || busy.value) {
    return
  }
  busy.value = 'draft'
  try {
    await props.client.saveReviewDraft(selected.value.id, { ...form })
    flash('评价草稿已保存')
    await load()
    emit('changed', '评价草稿已保存')
  } catch (e) {
    formError.value = e.message || '草稿保存失败'
  } finally {
    busy.value = ''
  }
}

async function submit() {
  if (!selected.value || busy.value || !validate()) {
    return
  }
  busy.value = 'submit'
  try {
    await props.client.submitReview(selected.value.id, { ...form })
    flash('评价已提交')
    await load()
    emit('changed', '评价已提交')
  } catch (e) {
    formError.value = e.message || '评价提交失败'
  } finally {
    busy.value = ''
  }
}

watch(() => [props.cycleId, props.scope], load)
watch([typeFilter, statusFilter], load)
onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-reviews">
    <section class="hcm-card hcm-toolbar">
      <div class="hcm-goal-toolbar">
        <label class="hcm-field">
          <span>绩效周期</span>
          <select :value="cycleId" aria-label="选择绩效周期" @change="emit('cycle-change', $event.target.value)">
            <option v-for="item in cycles" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>评价状态</span>
          <select v-model="statusFilter" aria-label="按评价状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in REVIEW_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="hcm-goal-toolbar-actions">
          <span class="hcm-badge tone-info">{{ scope === 'TEAM' ? '团队视图' : '个人视图' }}</span>
        </div>
      </div>
      <div class="hcm-subnav inline" style="margin-top: 12px;">
        <button
          v-for="tab in typeTabs"
          :key="tab.key"
          class="hcm-subnav-item"
          :class="{ active: typeFilter === tab.key }"
          type="button"
          @click="typeFilter = tab.key"
        >
          {{ tab.label }}
          <span v-if="tab.key !== 'ALL'" class="hcm-muted">· {{ data.summary[tab.key.toLowerCase()] || 0 }}</span>
        </button>
      </div>
      <p v-if="!canWrite" class="hcm-perm-hint">评价填写与提交已禁用：缺少 <code>hcm:perf:write</code> 权限。</p>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载评价任务…" />
    <StatusState v-else-if="data.error" state="error" title="评价任务加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!data.items.length" state="empty" title="暂无评价任务" description="当前周期与筛选条件下没有待填写的评价。" />

    <div v-else class="hcm-review-layout">
      <section class="hcm-card hcm-review-list">
        <div class="hcm-card-head">
          <h3>评价任务</h3>
          <span class="hcm-muted">共 {{ data.items.length }} 条 · 已提交 {{ data.summary.submitted || 0 }} 条</span>
        </div>
        <button
          v-for="item in data.items"
          :key="item.id"
          type="button"
          class="hcm-review-item"
          :class="{ active: selected?.id === item.id }"
          @click="selectReview(item)"
        >
          <div>
            <p class="hcm-cell-main">{{ item.employeeName }} · {{ item.typeLabel || item.type }}</p>
            <p class="hcm-muted hcm-cell-sub">
              {{ item.departmentName }} · 评价人 {{ item.reviewerName }} · 截止 {{ item.dueDate }}
            </p>
          </div>
          <span class="hcm-badge" :class="`tone-${reviewStatusMeta(item.status).tone}`">{{ reviewStatusMeta(item.status).label }}</span>
        </button>
      </section>

      <section class="hcm-card hcm-review-form">
        <template v-if="selected">
          <div class="hcm-card-head">
            <h3>{{ selected.typeLabel || selected.type }} · {{ selected.employeeName }}</h3>
            <span class="hcm-badge" :class="`tone-${reviewStatusMeta(selected.status).tone}`">{{ reviewStatusMeta(selected.status).label }}</span>
          </div>
          <p class="hcm-muted hcm-cell-sub">
            {{ selected.departmentName }} · {{ selected.positionName }} · 评价人 {{ selected.reviewerName }} · 截止 {{ selected.dueDate }}
          </p>

          <div class="hcm-form-grid" style="margin-top: 14px;">
            <label v-for="dimension in SCORE_DIMENSIONS" :key="dimension.key" class="hcm-field">
              <span>{{ dimension.label }}（1-5）</span>
              <input
                v-model.number="form.scores[dimension.key]"
                type="number"
                min="1"
                max="5"
                step="0.1"
                :disabled="isSubmitted || !canWrite"
              />
            </label>
            <label class="hcm-field">
              <span>评价等级</span>
              <select v-model="form.overall" :disabled="isSubmitted || !canWrite">
                <option value="">请选择等级</option>
                <option v-for="item in RESULT_GRADES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
          </div>

          <label class="hcm-field" style="margin-top: 12px;">
            <span>主要业绩与亮点 *</span>
            <textarea v-model="form.highlights" rows="3" :disabled="isSubmitted || !canWrite" placeholder="结合目标与关键结果说明达成情况"></textarea>
          </label>
          <label class="hcm-field" style="margin-top: 12px;">
            <span>待改进与建议</span>
            <textarea v-model="form.improvements" rows="2" :disabled="isSubmitted || !canWrite" placeholder="指出需要提升的方向"></textarea>
          </label>
          <label class="hcm-field" style="margin-top: 12px;">
            <span>综合评价意见</span>
            <textarea v-model="form.comment" rows="2" :disabled="isSubmitted || !canWrite" placeholder="补充评价说明"></textarea>
          </label>

          <p v-if="formError" class="hcm-form-error">{{ formError }}</p>
          <p v-if="isSubmitted" class="hcm-muted hcm-cell-sub">
            已于 {{ selected.submittedAt }} 提交，若需调整请联系 HR 开启补充评价。
          </p>
          <p v-else-if="!canWrite" class="hcm-perm-hint">当前账号缺少 <code>hcm:perf:write</code> 权限，评价仅可查看。</p>

          <div v-if="!isSubmitted && canWrite" class="hcm-inline-actions">
            <button class="hcm-btn ghost" type="button" :disabled="Boolean(busy)" @click="saveDraft">
              {{ busy === 'draft' ? '保存中…' : '保存草稿' }}
            </button>
            <button class="hcm-btn primary" type="button" :disabled="Boolean(busy)" @click="submit">
              {{ busy === 'submit' ? '提交中…' : '提交评价' }}
            </button>
          </div>
        </template>
        <StatusState v-else state="empty" title="选择一条评价任务" description="从左侧列表选择自评、上级评或互评任务后填写评价。" />
      </section>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
