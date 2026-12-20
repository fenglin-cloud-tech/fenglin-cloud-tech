<script setup>
import { computed, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import { currency, timeText } from '../../format'

const props = defineProps({
  parts: { type: Array, default: () => [] },
  usages: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canIssue: { type: Boolean, default: false }
})

const emit = defineEmits(['retry'])

const filters = reactive({ keyword: '', onlyLow: false })

const filteredParts = computed(() => props.parts.filter(item => {
  const text = filters.keyword.trim().toLowerCase()
  const matched = !text || [item.no, item.name, item.model, item.warehouse]
    .some(value => String(value || '').toLowerCase().includes(text))
  return matched && (!filters.onlyLow || item.status === 'LOW')
}))

const filteredUsages = computed(() => {
  const text = filters.keyword.trim().toLowerCase()
  return props.usages.filter(item => !text || [item.requestNo, item.accountName, item.partNo, item.name, item.operator]
    .some(value => String(value || '').toLowerCase().includes(text)))
})
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">备件品类</span>
        <strong class="crm-stat-value">{{ parts.length }}</strong>
        <div class="crm-stat-foot"><span>低于安全库存</span><span class="crm-danger-text">{{ summary.lowStock }} 项</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">累计领用</span>
        <strong class="crm-stat-value">{{ summary.quantity }}</strong>
        <div class="crm-stat-foot"><span>领用记录</span><span class="crm-muted">{{ summary.total }} 条</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">领用成本</span>
        <strong class="crm-stat-value is-currency">{{ currency(summary.amount) }}</strong>
        <div class="crm-stat-foot"><span>计入服务成本</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">领用方式</span>
        <strong class="crm-stat-value" style="font-size: 16px;">工单内领用</strong>
        <div class="crm-stat-foot"><span>实时扣减库存</span><span class="crm-muted">按仓库</span></div>
      </div>
    </div>

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="filters.keyword" class="crm-input" type="search" placeholder="备件编码 / 名称 / 仓库 / 工单" aria-label="搜索备件" />
        </label>
        <label class="crm-check">
          <input v-model="filters.onlyLow" type="checkbox" aria-label="仅看低库存" />
          <span>仅看低于安全库存</span>
        </label>
      </div>
      <div class="crm-actions">
        <span class="crm-muted" style="font-size: 11px;">
          {{ canIssue ? '在服务工单详情内领用备件' : '无备件领用权限 · 仅可查看库存' }}
        </span>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载备件库存…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else>
      <div class="crm-card" style="margin-bottom: 18px;">
        <div class="crm-card-head">
          <div class="crm-card-title">备件库存 <em>{{ filteredParts.length }} 项</em></div>
          <span class="crm-muted" style="font-size: 11px;">安全库存预警 · 分仓管理</span>
        </div>
        <div class="crm-card-body">
          <div v-if="filteredParts.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 720px;">
              <thead>
                <tr>
                  <th>备件</th>
                  <th>型号</th>
                  <th>仓库</th>
                  <th class="is-right">库存</th>
                  <th class="is-right">安全库存</th>
                  <th class="is-right">单价</th>
                  <th>库存状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in filteredParts" :key="item.id">
                  <td>
                    <span class="crm-cell-main">{{ item.name }}</span>
                    <span class="crm-cell-sub">{{ item.no }}</span>
                  </td>
                  <td>{{ item.model }}</td>
                  <td>{{ item.warehouse }}</td>
                  <td class="is-right crm-num">{{ item.stock }} {{ item.unit }}</td>
                  <td class="is-right crm-num">{{ item.safetyStock }}</td>
                  <td class="is-right crm-num">{{ currency(item.unitPrice) }}</td>
                  <td>
                    <span class="crm-badge" :class="item.status === 'LOW' ? 'danger' : 'ok'">
                      {{ item.status === 'LOW' ? '低于安全库存' : '库存正常' }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-else state="empty" title="没有匹配的备件" description="调整关键词或取消低库存筛选。" />
        </div>
      </div>

      <div class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">领用明细 <em>{{ filteredUsages.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">按领用时间倒序</span>
        </div>
        <div class="crm-card-body">
          <div v-if="filteredUsages.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 720px;">
              <thead>
                <tr>
                  <th>工单</th>
                  <th>客户</th>
                  <th>备件</th>
                  <th class="is-right">数量</th>
                  <th class="is-right">金额</th>
                  <th>仓库</th>
                  <th>领用人</th>
                  <th>时间</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in filteredUsages" :key="item.id">
                  <td class="crm-cell-no">{{ item.requestNo }}</td>
                  <td>{{ item.accountName }}</td>
                  <td>
                    <span class="crm-cell-main">{{ item.name }}</span>
                    <span class="crm-cell-sub">{{ item.partNo }}</span>
                  </td>
                  <td class="is-right crm-num">{{ item.quantity }} {{ item.unit }}</td>
                  <td class="is-right crm-num">{{ currency(item.amount) }}</td>
                  <td>{{ item.warehouse }}</td>
                  <td>{{ item.operator }}</td>
                  <td>{{ timeText(item.at) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无备件领用记录。</p>
        </div>
      </div>
    </template>
  </section>
</template>
