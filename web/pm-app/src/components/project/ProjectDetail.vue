<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { currency, compactCurrency, dateText, percent, progressPercent, timeText } from '../../format'

const props = defineProps({
  project: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canEdit: { type: Boolean, default: false },
  canSubmit: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false }
})

const emit = defineEmits(['retry', 'edit', 'submit', 'approve'])

const milestones = computed(() => props.project?.milestones || [])
const budget = computed(() => props.project?.budget || {})
const budgetTotal = computed(() => ['labor', 'expense', 'procurement', 'contingency']
  .reduce((total, key) => total + Number(budget.value[key] || 0), 0))
const budgetRows = computed(() => [
  { key: 'labor', label: '人工预算' },
  { key: 'expense', label: '费用预算' },
  { key: 'procurement', label: '采购预算' },
  { key: 'contingency', label: '预备费' }
].map(item => ({
  ...item,
  amount: Number(budget.value[item.key] || 0),
  ratio: budgetTotal.value > 0 ? Number(budget.value[item.key] || 0) / budgetTotal.value : 0
})))

const recentTasks = computed(() => (props.project?.tasks || []).slice(0, 6))
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载项目详情…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="项目详情加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <div v-else-if="project" class="pm-project-detail">
    <div class="pm-detail-head">
      <div>
        <div class="pm-detail-title">
          <h3>{{ project.name }}</h3>
          <StatusBadge kind="project" :value="project.status" />
          <StatusBadge kind="health" :value="project.health" />
        </div>
        <p class="pm-muted">
          <span class="pm-cell-no">{{ project.no }}</span> · {{ project.customer || '内部项目' }} ·
          {{ project.manager }} · {{ project.department }}
        </p>
      </div>
      <div class="pm-actions">
        <button v-if="canEdit" class="pm-btn small" type="button" @click="emit('edit', project)">编辑项目</button>
        <button v-if="canSubmit" class="pm-btn small copper" type="button" @click="emit('submit', project)">提交审批</button>
        <button v-if="canApprove" class="pm-btn small primary" type="button" @click="emit('approve', project)">立项审批</button>
      </div>
    </div>

    <div class="pm-facts">
      <div class="pm-fact"><span>合同金额</span><strong class="pm-num">{{ currency(project.contractAmount) }}</strong></div>
      <div class="pm-fact"><span>预算总额</span><strong class="pm-num">{{ currency(project.budgetTotal || budgetTotal) }}</strong></div>
      <div class="pm-fact"><span>已归集成本</span><strong class="pm-num">{{ currency(project.costTotal) }}</strong></div>
      <div class="pm-fact"><span>已确认收入</span><strong class="pm-num">{{ currency(project.recognizedRevenue) }}</strong></div>
      <div class="pm-fact"><span>毛利率</span><strong class="pm-num" :class="{ 'pm-danger-text': project.grossMargin < 0 }">{{ percent(project.grossMargin, 1) }}</strong></div>
      <div class="pm-fact"><span>计划周期</span><strong>{{ dateText(project.startDate) }} ~ {{ dateText(project.endDate) }}</strong></div>
    </div>

    <div class="pm-card">
      <div class="pm-card-head">
        <h4>整体进度</h4>
        <span class="pm-muted">{{ progressPercent(project.progress) }}% · 完成 {{ project.doneTaskCount }} / {{ project.taskCount }} 个任务</span>
      </div>
      <div class="pm-progress is-lg"><span :style="`width: ${progressPercent(project.progress)}%`"></span></div>
      <p class="pm-muted" style="margin-top: 8px; font-size: 11.5px;">
        未关闭问题与风险 {{ project.openIssueCount }} 项，其中高等级 {{ project.highRiskCount }} 项。
      </p>
    </div>

    <div class="pm-detail-grid">
      <div class="pm-card">
        <div class="pm-card-head"><h4>里程碑</h4><span class="pm-muted">按计划权重</span></div>
        <div class="pm-mini-list">
          <div v-for="item in milestones" :key="item.id" class="pm-mini-row">
            <div>
              <strong>{{ item.name }}</strong>
              <span class="pm-cell-sub">{{ dateText(item.dueDate) }} · 权重 {{ item.weight }}%</span>
            </div>
            <div class="pm-actions">
              <span class="pm-num">{{ compactCurrency(item.amount) }}</span>
              <StatusBadge kind="milestone" :value="item.status" />
            </div>
          </div>
          <p v-if="!milestones.length" class="pm-muted">尚未设置里程碑。</p>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head"><h4>预算构成</h4><span class="pm-muted">{{ compactCurrency(budgetTotal) }}</span></div>
        <div v-for="row in budgetRows" :key="row.key" class="pm-budget-row">
          <span>{{ row.label }}</span>
          <div class="pm-progress"><span :style="`width: ${percent(row.ratio)}`"></span></div>
          <span class="pm-num">{{ compactCurrency(row.amount) }}</span>
        </div>
      </div>
    </div>

    <div class="pm-card">
      <div class="pm-card-head"><h4>近期任务</h4><span class="pm-muted">按 WBS 排序</span></div>
      <div class="pm-mini-list">
        <div v-for="task in recentTasks" :key="task.id" class="pm-mini-row">
          <div>
            <strong><span class="pm-cell-no">{{ task.wbs }}</span> {{ task.name }}</strong>
            <span class="pm-cell-sub">{{ task.owner }} · {{ dateText(task.startDate) }} ~ {{ dateText(task.endDate) }}</span>
          </div>
          <div class="pm-actions">
            <span class="pm-muted">{{ progressPercent(task.progress) }}%</span>
            <StatusBadge kind="task" :value="task.status" />
          </div>
        </div>
      </div>
    </div>

    <p class="pm-muted" style="font-size: 11.5px;">
      立项审批：{{ project.approval?.at ? `${timeText(project.approval.at)} · ${project.approver || '—'} · ${project.approval.comment || '无意见'}` : '尚未提交审批' }}
    </p>
  </div>
</template>
