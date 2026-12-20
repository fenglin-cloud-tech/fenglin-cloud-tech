<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { PLAN_STATUSES, planStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ status: 'ALL', year: 'ALL' })
const editor = reactive({ open: false, values: null, error: '', busy: false })
const review = reactive({ open: false, target: null, comment: '', error: '', busy: false })
const busyId = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)
const years = computed(() => {
  const list = [...new Set(data.items.map(item => item.year).filter(Boolean))]
  return list.sort((a, b) => b - a)
})

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function budgetUsage(plan) {
  if (!plan.budget) {
    return 0
  }
  return Math.min(100, Math.round(((plan.usedBudget + plan.committedBudget) / plan.budget) * 100))
}

function money(value) {
  return `¥${Number(value || 0).toLocaleString('zh-CN')}`
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingPlans({
      status: filters.status,
      year: filters.year
    })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '培训计划加载失败'
  } finally {
    data.loading = false
  }
}

function blankPlan() {
  return {
    name: '',
    year: new Date().getFullYear() + 1,
    departmentName: '集团总部',
    ownerName: '',
    budget: 100000,
    participantTarget: 30,
    startDate: '',
    endDate: ''
  }
}

function openCreate() {
  editor.values = blankPlan()
  editor.error = ''
  editor.open = true
}

async function save() {
  editor.error = ''
  if (!editor.values.name.trim()) {
    editor.error = '请填写培训计划名称'
    return
  }
  if (Number(editor.values.budget) <= 0) {
    editor.error = '请填写大于 0 的培训预算'
    return
  }
  editor.busy = true
  try {
    await props.client.createTrainingPlan({
      ...editor.values,
      name: editor.values.name.trim(),
      budget: Number(editor.values.budget) || 0,
      participantTarget: Number(editor.values.participantTarget) || 0,
      year: Number(editor.values.year)
    })
    editor.open = false
    flash('培训计划已创建为草稿，提交后可进入审批')
    emit('changed', '培训计划已创建')
    await load()
  } catch (e) {
    editor.error = e.message || '培训计划创建失败'
  } finally {
    editor.busy = false
  }
}

async function submitPlan(plan) {
  if (!props.canWrite || busyId.value) {
    return
  }
  busyId.value = plan.id
  try {
    await props.client.submitTrainingPlan(plan.id, { comment: '提交年度培训计划审批' })
    flash(`「${plan.name}」已提交审批`)
    emit('changed', '培训计划已提交审批')
    await load()
  } catch (e) {
    flash(e.message || '提交审批失败')
  } finally {
    busyId.value = ''
  }
}

function openReview(plan) {
  review.target = plan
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
    const id = review.target.id
    if (approve) {
      await props.client.approveTrainingPlan(id, {
        comment: review.comment.trim() || '预算与课程结构符合年度培训规划。'
      })
      flash(`「${review.target.name}」已审批通过`)
    } else {
      await props.client.rejectTrainingPlan(id, { comment: review.comment.trim() })
      flash(`「${review.target.name}」已驳回`)
    }
    review.open = false
    emit('changed', approve ? '培训计划已通过' : '培训计划已驳回')
    await load()
  } catch (e) {
    review.error = e.message || '审批失败'
  } finally {
    review.busy = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-plans">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>计划总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>审批中</span>
        <b>{{ data.summary.pending || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已批准</span>
        <b>{{ data.summary.approved || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>年度预算</span>
        <b>{{ money(data.summary.budget) }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已执行预算</span>
        <b>{{ money(data.summary.usedBudget) }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>计划状态</span>
          <select v-model="filters.status" aria-label="按计划状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in PLAN_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="hcm-field">
          <span>年度</span>
          <select v-model="filters.year" aria-label="按年度筛选" @change="load">
            <option value="ALL">全部年度</option>
            <option v-for="year in years" :key="year" :value="String(year)">{{ year }}</option>
          </select>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="filters.status = 'ALL'; filters.year = 'ALL'; load()">重置</button>
        <button class="hcm-btn small" type="button" @click="load">查询</button>
        <button
          class="hcm-btn small primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
          @click="openCreate"
        >
          新建计划
        </button>
      </div>
    </section>
    <p v-if="!canWrite" class="hcm-perm-hint">计划编制已禁用：缺少 <code>hcm:training:write</code> 权限。</p>
    <p v-if="!canApprove" class="hcm-perm-hint">计划审批已禁用：缺少 <code>hcm:training:publish</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载培训计划…" />
    <StatusState v-else-if="data.error" state="error" title="培训计划加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无培训计划" description="创建年度培训计划并提交审批后，可在计划下引用课程与预算。" />

    <div v-else class="hcm-training-plan-list">
      <article v-for="plan in data.items" :key="plan.id" class="hcm-card hcm-training-plan">
        <header class="hcm-training-plan-head">
          <div>
            <p class="hcm-muted hcm-cell-sub">{{ plan.code }} · {{ plan.year }} 年 · {{ plan.departmentName }}</p>
            <h4>{{ plan.name }}</h4>
          </div>
          <span class="hcm-badge" :class="`tone-${planStatusMeta(plan.status).tone}`">{{ planStatusMeta(plan.status).label }}</span>
        </header>

        <div class="hcm-training-plan-kv">
          <div><span>负责人</span><b>{{ plan.ownerName }}</b></div>
          <div><span>周期</span><b>{{ plan.startDate || '—' }} 至 {{ plan.endDate || '—' }}</b></div>
          <div><span>课程数</span><b>{{ plan.courseCount }}</b></div>
          <div><span>参训目标</span><b>{{ plan.participantActual }}/{{ plan.participantTarget }}</b></div>
        </div>

        <div class="hcm-training-budget">
          <div class="hcm-training-budget-head">
            <span class="hcm-muted">预算 {{ money(plan.budget) }} · 已用 {{ money(plan.usedBudget) }} · 已占用 {{ money(plan.committedBudget) }}</span>
            <b>{{ budgetUsage(plan) }}%</b>
          </div>
          <div class="hcm-progress thin" role="progressbar" :aria-valuenow="budgetUsage(plan)" aria-valuemin="0" aria-valuemax="100">
            <span :style="{ width: `${budgetUsage(plan)}%` }"></span>
          </div>
        </div>

        <ol class="hcm-training-plan-courses">
          <li v-for="course in plan.courses" :key="course.id || course.title">
            <span>{{ course.title }}</span>
            <span class="hcm-muted">{{ money(course.budget) }} · {{ course.sessions }} 场</span>
          </li>
          <li v-if="!plan.courses?.length" class="hcm-muted">暂未关联课程</li>
        </ol>

        <p v-if="plan.approvalComment" class="hcm-training-comment">
          审批意见：{{ plan.approvalComment }}
        </p>

        <footer class="hcm-training-plan-foot">
          <span class="hcm-muted">
            <template v-if="plan.submittedAt">提交 {{ plan.submittedAt }}</template>
            <template v-if="plan.approvedAt"> · 审批 {{ plan.approvedAt }}</template>
          </span>
          <div class="hcm-actions">
            <button
              v-if="['DRAFT', 'REJECTED'].includes(plan.status)"
              class="hcm-btn small"
              type="button"
              :disabled="!canWrite || busyId === plan.id"
              :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
              @click="submitPlan(plan)"
            >
              提交审批
            </button>
            <button
              v-if="plan.status === 'PENDING'"
              class="hcm-btn small primary"
              type="button"
              :disabled="!canApprove"
              :title="canApprove ? '' : '缺少 hcm:training:publish 权限'"
              @click="openReview(plan)"
            >
              审批
            </button>
          </div>
        </footer>
      </article>
    </div>

    <div v-if="editor.open" class="hcm-mask" @click.self="editor.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="新建培训计划">
        <div class="hcm-modal-head">
          <div>
            <h3>新建培训计划</h3>
            <p class="hcm-modal-sub hcm-muted">计划保存为草稿，提交审批通过后锁定预算。</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="editor.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field" style="grid-column: span 2;">
              <span>计划名称 *</span>
              <input v-model="editor.values.name" type="text" placeholder="如：2027 研发中心年度培训计划" />
            </label>
            <label class="hcm-field">
              <span>年度</span>
              <input v-model.number="editor.values.year" type="number" min="2024" max="2100" />
            </label>
            <label class="hcm-field">
              <span>归属部门</span>
              <input v-model="editor.values.departmentName" type="text" placeholder="如：研发中心" />
            </label>
            <label class="hcm-field">
              <span>负责人</span>
              <input v-model="editor.values.ownerName" type="text" placeholder="如：陈立" />
            </label>
            <label class="hcm-field">
              <span>预算（元） *</span>
              <input v-model.number="editor.values.budget" type="number" min="0" step="1000" />
            </label>
            <label class="hcm-field">
              <span>参训目标人数</span>
              <input v-model.number="editor.values.participantTarget" type="number" min="0" />
            </label>
            <label class="hcm-field">
              <span>开始日期</span>
              <input v-model="editor.values.startDate" type="date" />
            </label>
            <label class="hcm-field">
              <span>结束日期</span>
              <input v-model="editor.values.endDate" type="date" />
            </label>
          </div>
          <p v-if="editor.error" class="hcm-form-error">{{ editor.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="editor.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="editor.busy" @click="save">
            {{ editor.busy ? '保存中…' : '保存计划' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="review.open" class="hcm-mask" @click.self="review.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="培训计划审批">
        <div class="hcm-modal-head">
          <div>
            <h3>审批培训计划</h3>
            <p class="hcm-modal-sub hcm-muted">{{ review.target?.name }} · 预算 {{ money(review.target?.budget) }}</p>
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
