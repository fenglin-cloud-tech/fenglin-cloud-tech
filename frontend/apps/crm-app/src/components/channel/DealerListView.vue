<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ADMISSION_STAGES, DEALER_LEVELS, DEALER_STATUSES, metaOf } from '../../constants'
import { compactCurrency, currency, percent } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  summary: { type: Object, default: null },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'create', 'approve', 'retry'])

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
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-6">
      <div class="crm-stat">
        <span class="crm-stat-label">经销商</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>合作中</span><span class="crm-ok-text">{{ summary.active }} 家</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待准入</span>
        <strong class="crm-stat-value crm-warn-text">{{ summary.pending }}</strong>
        <div class="crm-stat-foot"><span>准入审核</span><span class="crm-warn-text">待处理</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已暂停</span>
        <strong class="crm-stat-value crm-danger-text">{{ summary.suspended }}</strong>
        <div class="crm-stat-foot"><span>暂停新单</span><span class="crm-muted">合规</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">年度累计销售</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.ytdSales) }}</strong>
        <div class="crm-stat-foot"><span>平均达成</span><span class="crm-muted">{{ percent(summary.avgAchievement, 1) }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待结返利</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.rebatePending) }}</strong>
        <div class="crm-stat-foot"><span>季度结算</span><span class="crm-warn-text">待确认</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">渠道政策</span>
        <strong class="crm-stat-value" style="font-size: 16px;">四级政策</strong>
        <div class="crm-stat-foot"><span>战略 / 金 / 银 / 铜</span><span class="crm-muted">等级</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="渠道操作已按权限收起"
      description="当前角色可查看经销商与准入信息，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="form.keyword" class="crm-input" type="search" placeholder="经销商 / 编码 / 区域 / 联系人" aria-label="搜索经销商" @keyup.enter="search" />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">合作状态</span>
          <select v-model="form.status" class="crm-select" aria-label="合作状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in DEALER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">经销等级</span>
          <select v-model="form.level" class="crm-select" aria-label="经销等级">
            <option value="ALL">全部等级</option>
            <option v-for="item in DEALER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <div class="crm-actions">
        <button v-if="actions.create?.visible" class="crm-btn copper" type="button" @click="emit('create')">
          + 经销商准入申请
        </button>
        <span v-if="!actions.create?.visible" class="crm-muted" style="font-size: 11px;">
          无经销商维护权限 · 仅可查看
        </span>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载经销商…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的经销商"
      description="可按区域、等级或准入状态查询，也可发起新的准入申请。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th style="min-width: 210px;">经销商</th>
              <th>区域 / 联系人</th>
              <th>等级</th>
              <th>状态</th>
              <th class="is-right">年度目标 / 累计</th>
              <th>达成率</th>
              <th class="is-right">待结返利</th>
              <th class="is-right">渠道订单</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.name }}</span>
                </button>
                <span class="crm-cell-sub">{{ item.no }} · {{ item.owner }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.region }} · {{ item.city }}</span>
                <span class="crm-cell-sub">{{ item.contact }} {{ item.phone }}</span>
              </td>
              <td><span class="crm-badge" :class="DEALER_LEVELS.find(level => level.value === item.level)?.tone || 'gray'">{{ DEALER_LEVELS.find(level => level.value === item.level)?.label || item.level }}</span></td>
              <td>
                <StatusBadge kind="dealer" :value="item.status" />
                <span class="crm-cell-sub">准入 {{ metaOf(ADMISSION_STAGES, item.admissionStage).label }}</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.annualTarget) }}</span>
                <span class="crm-cell-sub">累计 {{ currency(item.ytdSales) }}</span>
              </td>
              <td>
                <div class="crm-progress"><span :style="{ width: `${Math.min(100, Number(item.achievementRate || 0) * 100)}%` }"></span></div>
                <span class="crm-cell-sub">{{ percent(item.achievementRate, 1) }}</span>
              </td>
              <td class="is-right crm-num">{{ currency(item.rebatePending || 0) }}</td>
              <td class="is-right">
                <span class="crm-num">{{ item.orderCount }}</span>
                <span class="crm-cell-sub">库存 {{ currency(item.inventoryValue) }}</span>
              </td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
                  <button
                    v-if="item.status === 'PENDING'"
                    class="crm-link-btn"
                    type="button"
                    :disabled="!actions.approve?.visible"
                    :title="actions.approve?.visible ? '' : actions.approve?.reason"
                    @click="emit('approve', item)"
                  >
                    准入审批
                  </button>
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
      <p v-if="items.some(item => item.status === 'PENDING')" class="crm-hint" style="margin-top: 12px;">
        准入审批通过后经销商状态变为「合作中」，按所选等级应用折扣、返利与账期政策；驳回需填写原因。
      </p>
    </template>
  </section>
</template>
