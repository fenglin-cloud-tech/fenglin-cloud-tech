<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import { SERVICE_ISSUE_TYPES, SLA_STATUSES, metaOf } from '../../constants'
import { percent, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  summary: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'retry', 'view'])

const form = reactive({
  keyword: props.filters.keyword || '',
  followUp: props.filters.followUp || 'ALL',
  satisfaction: props.filters.satisfaction || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.followUp = 'ALL'
  form.satisfaction = 'ALL'
  emit('reset')
}

function slaMeta(value) {
  return metaOf(SLA_STATUSES, value)
}

function issueLabel(value) {
  return metaOf(SERVICE_ISSUE_TYPES, value).label
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">已解决工单</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>已回访</span><span class="crm-ok-text">{{ summary.followed }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待回访</span>
        <strong class="crm-stat-value crm-warn-text">{{ summary.pending }}</strong>
        <div class="crm-stat-foot"><span>需 48 小时内完成</span><span class="crm-muted">回访</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">平均满意度</span>
        <strong class="crm-stat-value">{{ summary.avgSatisfaction || '—' }}</strong>
        <div class="crm-stat-foot"><span>满分 5.0</span><span class="crm-muted">回访评分</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">满意率（≥4 分）</span>
        <strong class="crm-stat-value">{{ percent(summary.satisfiedRate || 0, 1) }}</strong>
        <div class="crm-stat-foot"><span>服务质量</span><span class="crm-muted">近 90 天</span></div>
      </div>
    </div>

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="form.keyword" class="crm-input" type="search" placeholder="工单号 / 客户 / 工程师 / 解决方案" aria-label="搜索服务记录" @keyup.enter="search" />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">回访状态</span>
          <select v-model="form.followUp" class="crm-select" aria-label="回访状态">
            <option value="ALL">全部</option>
            <option value="DONE">已回访</option>
            <option value="PENDING">待回访</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">满意度</span>
          <select v-model="form.satisfaction" class="crm-select" aria-label="满意度">
            <option value="ALL">全部</option>
            <option value="HIGH">满意（≥4）</option>
            <option value="LOW">不满意（≤2）</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载服务记录与回访…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的服务记录"
      description="服务记录来自已解决或已关闭的工单，可按回访状态与满意度筛选。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>工单 / 客户</th>
              <th>问题类型</th>
              <th>工程师</th>
              <th>解决时间</th>
              <th>SLA</th>
              <th>回访</th>
              <th>满意度</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.requestNo }}</span>
                </button>
                <span class="crm-cell-sub">{{ item.accountName }} · {{ item.product }}</span>
              </td>
              <td>{{ issueLabel(item.issueType) }}</td>
              <td>{{ item.engineerName || '—' }}</td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ timeText(item.resolvedAt || item.closedAt) }}</span>
                <span class="crm-cell-sub">历时 {{ item.durationMinutes }} 分钟</span>
              </td>
              <td>
                <span class="crm-badge" :class="slaMeta(item.slaState).tone">{{ slaMeta(item.slaState).label }}</span>
              </td>
              <td>
                <span v-if="item.followUpAt" class="crm-cell-main" style="font-weight: 500;">{{ timeText(item.followUpAt) }}</span>
                <span v-else class="crm-badge warn">待回访</span>
              </td>
              <td>
                <span v-if="item.satisfaction" class="crm-cell-main" style="font-weight: 500;">{{ item.satisfaction }} / 5</span>
                <span v-else class="crm-muted">—</span>
                <span v-if="item.comment" class="crm-cell-sub">{{ item.comment }}</span>
              </td>
              <td class="is-right">
                <button class="crm-link-btn" type="button" @click="emit('view', item)">工单详情</button>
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
