<script setup>
import { reactive, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import { VOUCHER_STATUSES, pageSizeText, voucherStatusMeta } from '../constants'
import { amountCell } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: {
    type: Object,
    default: () => ({ period: '', status: 'ALL', keyword: '' })
  },
  periods: { type: Array, default: () => [] },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'create', 'view'])

const form = reactive({
  period: props.filters.period || '',
  status: props.filters.status || 'ALL',
  keyword: props.filters.keyword || ''
})

watch(
  () => props.filters,
  value => {
    if (!value) {
      return
    }
    form.period = value.period || ''
    form.status = value.status || 'ALL'
    form.keyword = value.keyword || ''
  },
  { deep: true }
)

const pageCount = () => Math.max(1, Math.ceil(props.total / props.size))

function submitSearch() {
  emit('search', {
    period: form.period,
    status: form.status,
    keyword: form.keyword.trim()
  })
}

function reset() {
  form.period = props.periods.find(item => item.status === 'OPEN')?.id || props.periods[0]?.id || ''
  form.status = 'ALL'
  form.keyword = ''
  emit('reset')
}

function amountClass(value) {
  return value ? 'fin-num' : 'fin-num fin-muted'
}
</script>

<template>
  <section class="fin-vouchers">
    <div class="fin-toolbar card">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>会计期间</span>
          <select v-model="form.period" aria-label="按期间筛选">
            <option value="">全部期间</option>
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>凭证状态</span>
          <select v-model="form.status" aria-label="按状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in VOUCHER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field fin-keyword">
          <span>关键词</span>
          <input
            v-model="form.keyword"
            type="search"
            aria-label="搜索凭证"
            placeholder="凭证号、摘要、科目或制单人"
            @keyup.enter="submitSearch"
          />
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="submitSearch">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          凭证按「制单 → 审核 → 记账」三权分离流转；审核与记账按钮由权限与经办人共同判定。
        </div>
        <button v-if="canWrite" class="fin-btn primary small" type="button" @click="emit('create')">
          新增凭证
        </button>
      </div>
    </div>

    <div class="fin-card fin-list-card">
      <StatusState v-if="loading" state="loading" title="正在加载凭证…" />
      <StatusState
        v-else-if="error"
        state="error"
        title="凭证列表加载失败"
        :description="error"
        @retry="submitSearch"
      />
      <StatusState
        v-else-if="!items.length"
        state="empty"
        title="没有符合条件的凭证"
        description="调整期间、状态或关键词后重试"
      >
        <template #action>
          <button class="fin-btn" type="button" @click="reset">清空筛选</button>
        </template>
      </StatusState>

      <template v-else>
        <div class="fin-table-wrap">
          <table class="fin-table fin-voucher-table">
            <thead>
              <tr>
                <th>凭证号</th>
                <th>日期</th>
                <th>摘要</th>
                <th class="center">分录</th>
                <th class="right">借方合计</th>
                <th class="right">贷方合计</th>
                <th>状态</th>
                <th>制单人</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id">
                <td data-label="凭证号">
                  <button class="fin-link" type="button" @click="emit('view', item.id)">{{ item.no }}</button>
                </td>
                <td data-label="日期">{{ item.date }}</td>
                <td data-label="摘要" class="fin-cell-summary">{{ item.summary }}</td>
                <td data-label="分录" class="center">{{ item.lines?.length || 0 }}</td>
                <td data-label="借方合计" :class="amountClass(item.debitTotal)">{{ amountCell(item.debitTotal) }}</td>
                <td data-label="贷方合计" :class="amountClass(item.creditTotal)">{{ amountCell(item.creditTotal) }}</td>
                <td data-label="状态">
                  <StatusBadge
                    :label="voucherStatusMeta(item.status).label"
                    :tone="voucherStatusMeta(item.status).tone"
                  />
                </td>
                <td data-label="制单人">{{ item.createdBy || '—' }}</td>
                <td data-label="操作" class="right">
                  <button class="fin-btn small ghost" type="button" @click="emit('view', item.id)">查看</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="fin-pagination">
          <span class="fin-muted">{{ pageSizeText(total, page, size) }}</span>
          <div class="fin-page-buttons">
            <button
              class="fin-btn small"
              type="button"
              :disabled="page <= 1"
              @click="emit('page-change', page - 1)"
            >
              上一页
            </button>
            <span class="fin-muted fin-page-now">第 {{ page }} / {{ pageCount() }} 页</span>
            <button
              class="fin-btn small"
              type="button"
              :disabled="page >= pageCount()"
              @click="emit('page-change', page + 1)"
            >
              下一页
            </button>
          </div>
        </div>
      </template>
    </div>
  </section>
</template>
