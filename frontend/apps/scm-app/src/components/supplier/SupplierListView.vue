<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { SUPPLIER_LEVELS, SUPPLIER_STATUSES } from '../../constants'
import { amount, compactCurrency, currency, percent } from '../../format'
import { supplierActionStates } from '../../permissions'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  summary: { type: Object, default: null },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'search',
  'reset',
  'page-change',
  'size-change',
  'view',
  'create',
  'submit',
  'review',
  'retry'
])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  level: props.filters.level || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.level = 'ALL'
  emit('reset')
}

function actionOf(item) {
  return supplierActionStates(item, { permissionSet: props.permissionSet })
}

const gradeACount = computed(() => props.items.filter(item => item.grade === 'A' || item.grade === 'A_PLUS').length)
const averageScore = computed(() => {
  const scored = props.items.filter(item => Number(item.performanceScore) > 0)
  if (!scored.length) {
    return '—'
  }
  return (scored.reduce((total, item) => total + Number(item.performanceScore), 0) / scored.length).toFixed(1)
})
</script>

<template>
  <section>
    <div v-if="summary" class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">供应商总数</span>
        <strong class="scm-stat-value">{{ summary.total }}</strong>
        <div class="scm-stat-foot"><span>合格在册 {{ summary.active }}</span><span class="scm-ok-text">准入通过率 {{ summary.total ? percent(summary.active / summary.total, 0) : '—' }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">待准入审核</span>
        <strong class="scm-stat-value">{{ summary.pendingReview }}</strong>
        <div class="scm-stat-foot"><span>资质与现场审核</span><span class="scm-warn-text">需在 3 个工作日内处理</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">冻结 / 黑名单</span>
        <strong class="scm-stat-value">{{ summary.frozen + summary.blacklist }}</strong>
        <div class="scm-stat-foot"><span>冻结 {{ summary.frozen }}</span><span class="scm-danger-text">黑名单 {{ summary.blacklist }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">年度采购额</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.amountYtd) }}</strong>
        <div class="scm-stat-foot"><span>含税累计</span><span class="scm-muted">CNY</span></div>
      </div>
      <div class="scm-stat is-accent">
        <span class="scm-stat-label">A 级战略供应商</span>
        <strong class="scm-stat-value">{{ gradeACount }}<em class="scm-stat-unit">家</em></strong>
        <div class="scm-stat-foot"><span>平均绩效</span><span>{{ averageScore }} 分</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="供应商写操作已按权限收起"
      description="当前角色可查看供应商档案，以下入口已隐藏或禁用："
    />

    <div class="scm-toolbar scm-toolbar-stack">
      <div class="scm-filter-row scm-filter-grid">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <span class="scm-search">
            <input
              v-model="form.keyword"
              class="scm-input"
              type="search"
              placeholder="供应商编码 / 名称 / 联系人 / 税号"
              aria-label="搜索供应商"
              @keyup.enter="search"
            />
          </span>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">状态</span>
          <select v-model="form.status" class="scm-select" aria-label="供应商状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in SUPPLIER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">供应商等级</span>
          <select v-model="form.level" class="scm-select" aria-label="供应商等级">
            <option value="ALL">全部等级</option>
            <option v-for="item in SUPPLIER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="scm-filter-actions">
          <button class="scm-btn primary" type="button" @click="search">查询</button>
          <button class="scm-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!permissionSet?.has('scm:supplier:write')"
          :title="!permissionSet?.has('scm:supplier:write') ? '缺少权限 scm:supplier:write，无法新建供应商' : ''"
          @click="emit('create')"
        >
          新建供应商
        </button>
        <button class="scm-btn" type="button" @click="emit('search', { ...form })">刷新</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载供应商档案…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="供应商列表加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的供应商"
      description="尝试调整关键词、状态、分类或等级筛选条件。"
    >
      <template #action>
        <button class="scm-btn" type="button" @click="reset">重置筛选</button>
      </template>
    </StatusState>

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>供应商</th>
              <th>分类 / 等级</th>
              <th>状态</th>
              <th>联系人</th>
              <th>采购员</th>
              <th class="scm-cell-amount">绩效评分</th>
              <th class="scm-cell-amount">年度采购额</th>
              <th>最近更新</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id" class="is-clickable" @click="emit('view', item.id)">
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.name }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.code }}</span>
                  <span v-if="item.pendingQualifications" class="scm-cell-sub is-urgent">
                    {{ item.pendingQualifications }} 项资质临期或过期
                  </span>
                </div>
              </td>
              <td>
                <div class="scm-cell-inline">
                  <StatusBadge kind="category" :value="item.category" />
                  <StatusBadge kind="grade" :value="item.grade" />
                </div>
              </td>
              <td><StatusBadge kind="supplier" :value="item.status" /></td>
              <td>
                <div class="scm-cell-main">
                  <span>{{ item.contactName || '—' }}</span>
                  <span class="scm-cell-sub">{{ item.contactPhone || '—' }}</span>
                </div>
              </td>
              <td>{{ item.buyer || '—' }}</td>
              <td class="scm-cell-amount">
                <strong class="scm-num">{{ Number(item.performanceScore) > 0 ? Number(item.performanceScore).toFixed(1) : '—' }}</strong>
                <span v-if="item.performanceLevel" class="scm-cell-sub"><StatusBadge kind="level" :value="item.performanceLevel" /></span>
              </td>
              <td class="scm-cell-amount scm-num">{{ currency(item.amountYtd) }}</td>
              <td class="scm-cell-date">{{ item.updatedAt ? item.updatedAt.slice(0, 10) : '—' }}</td>
              <td class="scm-actions-cell" @click.stop>
                <button class="scm-btn small" type="button" @click="emit('view', item.id)">详情</button>
                <button
                  v-if="['DRAFT', 'REJECTED'].includes(item.status) && actionOf(item).submit.visible"
                  class="scm-btn small"
                  type="button"
                  :disabled="!actionOf(item).submit.allowed"
                  :title="actionOf(item).submit.reason"
                  @click="emit('submit', item)"
                >
                  提交准入
                </button>
                <button
                  v-if="item.status === 'PENDING_REVIEW' && actionOf(item).review.visible"
                  class="scm-btn small primary"
                  type="button"
                  :disabled="!actionOf(item).review.allowed"
                  :title="actionOf(item).review.reason"
                  @click="emit('review', item)"
                >
                  准入审核
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="total"
        :page="page"
        :size="size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />
      <p class="scm-list-foot scm-muted">
        供应商档案按租户隔离；绩效评分口径：交付 30% · 质量 30% · 价格 20% · 服务 20%，≥90 为 A+ 级。
        年度采购额 {{ amount(summary?.amountYtd) }} CNY。
      </p>
    </template>
  </section>
</template>
