<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { PROJECT_MANAGERS, PROJECT_STATUSES, PROJECT_TYPES } from '../../constants'
import { compactCurrency, currency, dateText, percent, progressPercent } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  summary: { type: Object, default: null },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'search', 'reset', 'page-change', 'size-change', 'view', 'create', 'submit', 'approve', 'retry'
])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  type: props.filters.type || 'ALL',
  manager: props.filters.manager || 'ALL'
})

const managers = computed(() => PROJECT_MANAGERS)

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.type = 'ALL'
  form.manager = 'ALL'
  emit('reset')
}

function canSubmit(item) {
  return props.canWrite && ['DRAFT', 'REJECTED'].includes(item.status)
}

function canApproveRow(item) {
  return props.canApprove && item.status === 'PENDING_APPROVAL'
}
</script>

<template>
  <section>
    <div v-if="summary" class="pm-stat-grid cols-5">
      <div class="pm-stat">
        <span class="pm-stat-label">项目总数</span>
        <strong class="pm-stat-value">{{ summary.total }}</strong>
        <div class="pm-stat-foot"><span>执行中 {{ summary.active }}</span><span class="pm-muted">平均进度 {{ summary.avgProgress }}%</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">待立项审批</span>
        <strong class="pm-stat-value">{{ summary.pendingApproval }}</strong>
        <div class="pm-stat-foot"><span>需项目总监审批</span><span class="pm-warn-text">及时办理</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">风险与关注项目</span>
        <strong class="pm-stat-value">{{ summary.atRisk }}</strong>
        <div class="pm-stat-foot"><span>健康度非绿</span><span class="pm-danger-text">需跟踪</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">合同总额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.contractAmount) }}</strong>
        <div class="pm-stat-foot"><span>全部项目</span><span class="pm-muted">CNY</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">预算总额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.budgetAmount) }}</strong>
        <div class="pm-stat-foot"><span>人工 / 费用 / 采购</span><span class="pm-muted">含预备费</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="立项与计划写操作已按权限收起"
      description="当前角色可查看项目台账，以下入口已隐藏或禁用："
    />

    <div class="pm-toolbar">
      <div class="pm-filter-row">
        <label class="pm-field is-wide">
          <span class="pm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="pm-input"
            type="search"
            placeholder="项目名称 / 编号 / 客户 / 负责人"
            aria-label="搜索项目"
            @keyup.enter="search"
          />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">项目状态</span>
          <select v-model="form.status" class="pm-select" aria-label="项目状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in PROJECT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="pm-field">
          <span class="pm-field-label">项目类型</span>
          <select v-model="form.type" class="pm-select" aria-label="项目类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in PROJECT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="pm-field">
          <span class="pm-field-label">项目经理</span>
          <select v-model="form.manager" class="pm-select" aria-label="项目经理">
            <option value="ALL">全部经理</option>
            <option v-for="item in managers" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <div class="pm-actions">
          <button class="pm-btn small" type="button" @click="reset">重置</button>
          <button class="pm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="canWrite" class="pm-btn copper" type="button" @click="emit('create')">
        + 新建项目
      </button>
      <span v-else class="pm-muted" style="font-size: 11px;">无新建权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载项目台账…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="项目台账加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的项目"
      description="调整筛选条件，或新建项目并发起立项审批。"
    />
    <template v-else>
      <div class="pm-table-wrap">
        <table class="pm-table">
          <thead>
            <tr>
              <th>项目</th>
              <th>状态 / 健康度</th>
              <th>项目经理</th>
              <th class="is-right">合同额</th>
              <th>进度</th>
              <th class="is-right">成本 / 毛利</th>
              <th>计划周期</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="pm-link-btn" type="button" @click="emit('view', item)">
                  <span class="pm-cell-main">{{ item.name }}</span>
                </button>
                <span class="pm-cell-sub">
                  <span class="pm-cell-no">{{ item.no }}</span> · {{ item.customer || '内部项目' }} ·
                  {{ item.taskCount }} 个任务
                </span>
              </td>
              <td>
                <div style="display: flex; gap: 5px; flex-wrap: wrap;">
                  <StatusBadge kind="project" :value="item.status" />
                  <StatusBadge kind="health" :value="item.health" />
                </div>
              </td>
              <td>
                <span class="pm-cell-main" style="font-weight: 500;">{{ item.manager || '—' }}</span>
                <span class="pm-cell-sub">{{ item.department || '—' }}</span>
              </td>
              <td class="is-right">
                <span class="pm-num">{{ currency(item.contractAmount) }}</span>
                <span class="pm-cell-sub">{{ item.type === 'RND' ? '研发投入' : '含税合同' }}</span>
              </td>
              <td style="min-width: 120px;">
                <div class="pm-progress" :title="`${progressPercent(item.progress)}%`">
                  <span :style="`width: ${progressPercent(item.progress)}%`"></span>
                </div>
                <span class="pm-cell-sub">{{ progressPercent(item.progress) }}% · 完成 {{ item.doneTaskCount }} 个任务</span>
              </td>
              <td class="is-right">
                <span class="pm-num">{{ compactCurrency(item.costTotal) }}</span>
                <span class="pm-cell-sub" :class="{ 'pm-ok-text': item.grossMargin > 0.15, 'pm-danger-text': item.grossMargin < 0 }">
                  毛利率 {{ percent(item.grossMargin, 1) }}
                </span>
              </td>
              <td>
                <span class="pm-cell-main" style="font-weight: 500;">{{ dateText(item.startDate) }}</span>
                <span class="pm-cell-sub">至 {{ dateText(item.endDate) }}</span>
              </td>
              <td class="is-right">
                <div class="pm-actions">
                  <button class="pm-link-btn" type="button" @click="emit('view', item)">详情</button>
                  <button
                    v-if="canSubmit(item)"
                    class="pm-link-btn"
                    type="button"
                    @click="emit('submit', item)"
                  >提交审批</button>
                  <button
                    v-if="canApproveRow(item)"
                    class="pm-link-btn"
                    type="button"
                    @click="emit('approve', item)"
                  >审批</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <Pager
        :total="total"
        :page="page"
        :size="size"
        @change="value => emit('page-change', value)"
        @size-change="value => emit('size-change', value)"
      />
    </template>
  </section>
</template>
