<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { amount, compactCurrency, dateText, percent, quantity } from '../../format'

const props = defineProps({
  freight: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {}, selected: null }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'select', 'confirm', 'dispute', 'retry'])

const filters = reactive({
  keyword: props.freight.filters?.keyword || '',
  status: props.freight.filters?.status || 'ALL'
})

const disputeOpen = ref(false)
const disputeReason = ref('')
const formError = ref('')

const canSettle = computed(() => Boolean(props.permissionSet?.has('scm:logistics:settle')))
const summary = computed(() => props.freight.summary || {})
const selected = computed(() => props.freight.selected || null)

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  emit('search', { ...filters })
}

function openDispute(item) {
  formError.value = ''
  disputeReason.value = ''
  emit('select', item)
  disputeOpen.value = true
}

function submitDispute() {
  if (!disputeReason.value.trim()) {
    formError.value = '请填写差异原因，便于承运商复核'
    return
  }
  emit('dispute', selected.value, disputeReason.value)
  disputeOpen.value = false
}

defineExpose({ submitDispute })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">待对账账单</span>
        <strong class="scm-stat-value">{{ summary.pending || 0 }}</strong>
        <div class="scm-stat-foot"><span>待确认 / 已匹配</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">差异账单</span>
        <strong class="scm-stat-value scm-danger-text">{{ summary.disputed || 0 }}</strong>
        <div class="scm-stat-foot"><span>计费重量 / 单价不符</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">差异金额</span>
        <strong class="scm-stat-value is-currency scm-danger-text">{{ compactCurrency(summary.diffAmount) }}</strong>
        <div class="scm-stat-foot"><span>承运商账单 - 系统计费</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">应付合计</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.amount) }}</strong>
        <div class="scm-stat-foot"><span>未含税</span><span class="scm-muted">{{ summary.total || 0 }} 张账单</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已结算</span>
        <strong class="scm-stat-value is-currency scm-ok-text">{{ compactCurrency(summary.paidAmount) }}</strong>
        <div class="scm-stat-foot"><span>银企付款回单归档</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="运费对账操作已按权限收起"
      description="当前角色可查看运费账单与差异明细，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="账单号 / 承运商 / 账期" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">对账状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="PENDING">待对账</option>
            <option value="MATCHED">已匹配</option>
            <option value="DISPUTED">有差异</option>
            <option value="CONFIRMED">已确认</option>
            <option value="SETTLED">已结算</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <span class="scm-muted" style="font-size: 11.5px;">确认对账后差异清零并进入付款流程</span>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="freight.loading" state="loading" title="正在加载运费账单…" />
    <StatusState v-else-if="freight.error" state="error" title="运费账单加载失败" :description="freight.error" @retry="emit('retry')" />
    <StatusState v-else-if="!freight.items.length" state="empty" title="暂无运费账单" description="承运商月结账单推送后在此对账确认。" />

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>账单号</th>
              <th>承运商</th>
              <th>账期</th>
              <th class="scm-cell-amount">运单数</th>
              <th class="scm-cell-amount">账单金额</th>
              <th class="scm-cell-amount">系统计费</th>
              <th class="scm-cell-amount">差异</th>
              <th>到期日</th>
              <th>状态</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in freight.items"
              :key="item.id"
              :class="{ 'is-selected': selected?.id === item.id }"
              @click="emit('select', item)"
            >
              <td class="scm-cell-no">{{ item.no }}</td>
              <td>{{ item.carrierName }}</td>
              <td>{{ item.period }}</td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.waybillCount) }}</td>
              <td class="scm-cell-amount scm-num">{{ amount(item.amount) }}</td>
              <td class="scm-cell-amount scm-num">{{ amount(item.systemAmount) }}</td>
              <td class="scm-cell-amount scm-num" :class="{ 'scm-danger-text': Number(item.diffAmount) !== 0 }">
                {{ amount(item.diffAmount) }}
              </td>
              <td class="scm-cell-date">{{ dateText(item.dueDate) }}</td>
              <td><StatusBadge kind="freight" :value="item.status" /></td>
              <td class="scm-actions-cell" @click.stop>
                <button
                  class="scm-btn small primary"
                  type="button"
                  :disabled="!canSettle || item.status === 'SETTLED'"
                  :title="!canSettle ? '缺少权限 scm:logistics:settle' : item.status === 'SETTLED' ? '该账单已结算，无需重复确认' : ''"
                  @click="emit('confirm', item)"
                >
                  确认对账
                </button>
                <button
                  class="scm-btn small"
                  type="button"
                  :disabled="!canSettle || ['DISPUTED', 'SETTLED'].includes(item.status)"
                  :title="!canSettle ? '缺少权限 scm:logistics:settle' : ['DISPUTED', 'SETTLED'].includes(item.status) ? '已提出差异或已结算的账单不可重复申诉' : ''"
                  @click="openDispute(item)"
                >
                  差异申诉
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="freight.total"
        :page="freight.page"
        :size="freight.size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />

      <div v-if="selected" class="scm-card" style="margin-top: 14px;">
        <div class="scm-card-head">
          <div>
            <h3>{{ selected.no }} · {{ selected.carrierName }}</h3>
            <span class="scm-head-note">账期 {{ selected.period }} · 税率 {{ percent(selected.taxRate) }} · 确认人 {{ selected.confirmedBy || '—' }}</span>
          </div>
          <StatusBadge kind="freight" :value="selected.status" />
        </div>
        <div class="scm-card-body">
          <dl class="scm-kv">
            <div class="scm-kv-item"><dt class="scm-kv-label">账单金额</dt><dd class="scm-kv-value scm-num">{{ amount(selected.amount) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">税额</dt><dd class="scm-kv-value scm-num">{{ amount(selected.taxAmount) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">含税应付</dt><dd class="scm-kv-value scm-num">{{ amount(selected.payable) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">差异率</dt><dd class="scm-kv-value scm-num">{{ percent(selected.diffRate) }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ selected.remark || '—' }}</dd></div>
          </dl>
        </div>
        <div class="scm-card-body" style="padding: 0;">
          <table class="scm-mini-table">
            <thead>
              <tr>
                <th>运单号</th>
                <th>线路</th>
                <th class="scm-cell-amount">计费重 (kg)</th>
                <th class="scm-cell-amount">账单金额</th>
                <th class="scm-cell-amount">系统计费</th>
                <th class="scm-cell-amount">差异</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in selected.lines" :key="line.waybillNo">
                <td class="scm-cell-no">{{ line.waybillNo }}</td>
                <td>{{ line.route }}</td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.weight) }}</td>
                <td class="scm-cell-amount scm-num">{{ amount(line.amount) }}</td>
                <td class="scm-cell-amount scm-num">{{ amount(line.systemAmount) }}</td>
                <td class="scm-cell-amount scm-num" :class="{ 'scm-danger-text': Number(line.diff) !== 0 }">{{ amount(line.diff) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <div v-if="disputeOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="运费差异申诉">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>运费差异申诉</h2><p>{{ selected?.no }} · 差异金额 {{ amount(selected?.diffAmount) }}</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="disputeOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="formError" class="scm-dialog-error" role="alert">{{ formError }}</p>
          <label class="scm-field">
            <span class="scm-field-label scm-required">差异原因</span>
            <textarea v-model="disputeReason" class="scm-textarea" rows="3" placeholder="例如：3 单计费重量与系统称重不符，请承运商复核"></textarea>
          </label>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">申诉后账单状态变为「有差异」，确认前不计入付款计划。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="disputeOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitDispute">提交申诉</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
