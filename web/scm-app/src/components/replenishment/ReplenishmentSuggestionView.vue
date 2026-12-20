<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { amount, compactCurrency, dateText, quantity } from '../../format'

const props = defineProps({
  suggestions: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {} }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'approve', 'execute', 'dismiss', 'retry'])

const filters = reactive({
  keyword: props.suggestions.filters?.keyword || '',
  type: props.suggestions.filters?.type || 'ALL',
  status: props.suggestions.filters?.status || 'ALL'
})

const canApprove = computed(() => Boolean(props.permissionSet?.has('scm:replenish:write')))
const canExecute = computed(() => Boolean(props.permissionSet?.has('scm:replenish:write')))
const summary = computed(() => props.suggestions.summary || {})

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.type = 'ALL'
  filters.status = 'ALL'
  emit('search', { ...filters })
}
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">建议总数</span>
        <strong class="scm-stat-value">{{ summary.total || 0 }}</strong>
        <div class="scm-stat-foot"><span>补货 + 调拨</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">待处理</span>
        <strong class="scm-stat-value scm-warn-text">{{ summary.pending || 0 }}</strong>
        <div class="scm-stat-foot"><span>需计划员确认</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已批准</span>
        <strong class="scm-stat-value">{{ summary.approved || 0 }}</strong>
        <div class="scm-stat-foot"><span>待执行下单或调拨</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已执行</span>
        <strong class="scm-stat-value scm-ok-text">{{ summary.executed || 0 }}</strong>
        <div class="scm-stat-foot"><span>已生成采购 / 调拨单</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">预计金额</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.amount) }}</strong>
        <div class="scm-stat-foot"><span>按标准成本估算</span><span class="scm-muted">CNY</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="补货建议审批与执行已按权限收起"
      description="当前角色可查看补货与调拨建议，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="建议号 / 物料 / 仓库" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">建议类型</span>
          <select v-model="filters.type" class="scm-select">
            <option value="ALL">全部</option>
            <option value="REPLENISH">补货建议</option>
            <option value="TRANSFER">调拨建议</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">处理状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="PENDING">待处理</option>
            <option value="APPROVED">已批准</option>
            <option value="EXECUTED">已执行</option>
            <option value="DISMISSED">已忽略</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <span class="scm-muted" style="font-size: 11.5px;">审批与执行统一走 scm:replenish:write</span>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="suggestions.loading" state="loading" title="正在加载补货与调拨建议…" />
    <StatusState v-else-if="suggestions.error" state="error" title="补货建议加载失败" :description="suggestions.error" @retry="emit('retry')" />
    <StatusState v-else-if="!suggestions.items.length" state="empty" title="暂无补货建议" description="策略参数与预测更新后，系统会自动生成补货与调拨建议。" />

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>建议号</th>
              <th>类型</th>
              <th>物料</th>
              <th>目标仓 / 来源仓</th>
              <th class="scm-cell-amount">建议数量</th>
              <th class="scm-cell-amount">可用 / 再订货点</th>
              <th>紧急度</th>
              <th>需求日期</th>
              <th class="scm-cell-amount">预计金额</th>
              <th>状态</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in suggestions.items" :key="item.id">
              <td>
                <div class="scm-cell-main">
                  <strong class="scm-cell-no">{{ item.no }}</strong>
                  <span class="scm-cell-sub">{{ item.sourceRef }}</span>
                </div>
              </td>
              <td><StatusBadge kind="suggestionType" :value="item.type" /></td>
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                </div>
              </td>
              <td>
                <div class="scm-cell-main">
                  <span>{{ item.warehouseName }}</span>
                  <span class="scm-cell-sub">{{ item.type === 'TRANSFER' ? `来自 ${item.fromWarehouseName}` : '外部采购' }}</span>
                </div>
              </td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.quantity) }} {{ item.unit }}</td>
              <td class="scm-cell-amount">
                <div class="scm-cell-main">
                  <span class="scm-num">{{ quantity(item.available) }}</span>
                  <span class="scm-cell-sub scm-num" :class="{ 'scm-danger-text': Number(item.gapToReorder) > 0 }">缺口 {{ quantity(item.gapToReorder) }}</span>
                </div>
              </td>
              <td><StatusBadge kind="urgency" :value="item.urgency" /></td>
              <td class="scm-cell-date">{{ dateText(item.requiredAt) }}</td>
              <td class="scm-cell-amount scm-num">{{ amount(item.estimatedAmount) }}</td>
              <td><StatusBadge kind="suggestion" :value="item.status" /></td>
              <td class="scm-actions-cell">
                <button
                  class="scm-btn small"
                  type="button"
                  :disabled="!canApprove || item.status !== 'PENDING'"
                  :title="!canApprove ? '缺少权限 scm:replenish:write' : item.status !== 'PENDING' ? '仅待处理建议可审批' : ''"
                  @click="emit('approve', item)"
                >
                  批准
                </button>
                <button
                  class="scm-btn small primary"
                  type="button"
                  :disabled="!canExecute || !['PENDING', 'APPROVED'].includes(item.status)"
                  :title="!canExecute ? '缺少权限 scm:replenish:write' : !['PENDING', 'APPROVED'].includes(item.status) ? '仅待处理或已批准建议可执行' : ''"
                  @click="emit('execute', item)"
                >
                  执行
                </button>
                <button
                  class="scm-btn small"
                  type="button"
                  :disabled="!canApprove || item.status !== 'PENDING'"
                  :title="!canApprove ? '缺少权限 scm:replenish:write' : item.status !== 'PENDING' ? '仅待处理建议可忽略' : ''"
                  @click="emit('dismiss', item)"
                >
                  忽略
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="suggestions.total"
        :page="suggestions.page"
        :size="suggestions.size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />
    </template>
  </section>
</template>
