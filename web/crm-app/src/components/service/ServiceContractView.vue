<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { MAINTENANCE_STATUSES, SERVICE_CONTRACT_STATUSES, metaOf } from '../../constants'
import { currency, dateText } from '../../format'

const props = defineProps({
  contracts: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  plans: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry'])

const filters = reactive({ keyword: '', status: 'ALL', planStatus: 'ALL' })

const filteredContracts = computed(() => props.contracts.filter(item => {
  const text = filters.keyword.trim().toLowerCase()
  const matched = !text || [item.no, item.name, item.accountName, item.owner]
    .some(value => String(value || '').toLowerCase().includes(text))
  return matched && (filters.status === 'ALL' || item.status === filters.status)
}))

const filteredPlans = computed(() => props.plans.filter(item => {
  const text = filters.keyword.trim().toLowerCase()
  const matched = !text || [item.no, item.name, item.accountName, item.engineerName, item.contractNo]
    .some(value => String(value || '').toLowerCase().includes(text))
  return matched && (filters.planStatus === 'ALL' || item.status === filters.planStatus)
}))

const visitPercent = contract => {
  const included = Number(contract.visitsIncluded || 0)
  if (!included) {
    return 0
  }
  return Math.min(100, Math.round((Number(contract.visitsUsed || 0) / included) * 100))
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">服务合同</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>生效中</span><span class="crm-ok-text">{{ summary.active }} 份</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">即将到期</span>
        <strong class="crm-stat-value crm-warn-text">{{ summary.expiring }}</strong>
        <div class="crm-stat-foot"><span>30 天内</span><span class="crm-warn-text">需续签</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">合同金额</span>
        <strong class="crm-stat-value is-currency">{{ currency(summary.amount) }}</strong>
        <div class="crm-stat-foot"><span>年度服务</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">包含现场次数</span>
        <strong class="crm-stat-value">{{ summary.visitsIncluded }}</strong>
        <div class="crm-stat-foot"><span>已使用</span><span class="crm-muted">{{ summary.visitsUsed }} 次</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">保养计划</span>
        <strong class="crm-stat-value">{{ plans.length }}</strong>
        <div class="crm-stat-foot"><span>待执行</span><span class="crm-muted">{{ plans.filter(item => item.status === 'PENDING').length }} 项</span></div>
      </div>
    </div>

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="filters.keyword" class="crm-input" type="search" placeholder="合同号 / 客户 / 计划 / 工程师" aria-label="搜索服务合同" />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">合同状态</span>
          <select v-model="filters.status" class="crm-select" aria-label="合同状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in SERVICE_CONTRACT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">保养状态</span>
          <select v-model="filters.planStatus" class="crm-select" aria-label="保养状态">
            <option value="ALL">全部保养</option>
            <option v-for="item in MAINTENANCE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载服务合同与保养计划…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else>
      <div class="crm-card" style="margin-bottom: 18px;">
        <div class="crm-card-head">
          <div class="crm-card-title">服务合同 <em>{{ filteredContracts.length }} 份</em></div>
          <span class="crm-muted" style="font-size: 11px;">SLA 响应 / 解决时限与现场次数</span>
        </div>
        <div class="crm-card-body">
          <div v-if="filteredContracts.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 860px;">
              <thead>
                <tr>
                  <th>合同</th>
                  <th>客户</th>
                  <th>服务等级</th>
                  <th class="is-right">合同金额</th>
                  <th>SLA</th>
                  <th>有效期</th>
                  <th>现场次数</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in filteredContracts" :key="item.id">
                  <td>
                    <span class="crm-cell-main">{{ item.no }}</span>
                    <span class="crm-cell-sub">{{ item.name }}</span>
                  </td>
                  <td>{{ item.accountName }}</td>
                  <td><span class="crm-badge gray">{{ item.level }}</span></td>
                  <td class="is-right crm-num">{{ currency(item.amount) }}</td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ item.responseHours }}h 响应</span>
                    <span class="crm-cell-sub">{{ item.resolveHours }}h 解决</span>
                  </td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.startDate) }} ~ {{ dateText(item.endDate) }}</span>
                  </td>
                  <td style="min-width: 110px;">
                    <div class="crm-progress"><span :style="{ width: `${visitPercent(item)}%` }"></span></div>
                    <span class="crm-cell-sub">{{ item.visitsUsed }} / {{ item.visitsIncluded }} 次</span>
                  </td>
                  <td><StatusBadge kind="serviceContract" :value="item.status" /></td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-else state="empty" title="没有匹配的服务合同" description="调整关键词或合同状态筛选。" />
        </div>
      </div>

      <div class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">保养计划 <em>{{ filteredPlans.length }} 项</em></div>
          <span class="crm-muted" style="font-size: 11px;">周期巡检与预防性维护</span>
        </div>
        <div class="crm-card-body">
          <div v-if="filteredPlans.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 820px;">
              <thead>
                <tr>
                  <th>计划</th>
                  <th>客户</th>
                  <th>周期</th>
                  <th>上次执行</th>
                  <th>下次计划</th>
                  <th>负责人</th>
                  <th>检查项</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in filteredPlans" :key="item.id">
                  <td>
                    <span class="crm-cell-main">{{ item.name }}</span>
                    <span class="crm-cell-sub">{{ item.no }} · {{ item.contractNo }}</span>
                  </td>
                  <td>{{ item.accountName }}</td>
                  <td><span class="crm-badge gray">{{ item.frequency }}</span></td>
                  <td>{{ dateText(item.lastDate) }}</td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.nextDate) }}</span>
                    <span v-if="item.status === 'OVERDUE'" class="crm-cell-sub crm-danger-text">已逾期</span>
                  </td>
                  <td>{{ item.engineerName || '待指派' }}</td>
                  <td class="crm-muted" style="font-size: 11.5px;">{{ (item.items || []).join(' / ') }}</td>
                  <td>
                    <span class="crm-badge" :class="metaOf(MAINTENANCE_STATUSES, item.status).tone">
                      {{ metaOf(MAINTENANCE_STATUSES, item.status).label }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-else state="empty" title="没有匹配的保养计划" description="调整关键词或保养状态筛选。" />
        </div>
      </div>
    </template>
  </section>
</template>
