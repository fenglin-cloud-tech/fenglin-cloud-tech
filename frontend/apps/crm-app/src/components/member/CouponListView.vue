<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { COUPON_STATUSES, COUPON_TYPES, MEMBER_LEVELS } from '../../constants'
import { currency, dateText, percent } from '../../format'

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

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  type: props.filters.type || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.type = 'ALL'
  emit('reset')
}

function valueText(item) {
  if (item.type === 'DISCOUNT') {
    return `${(Number(item.value || 0) * 10).toFixed(1)} 折`
  }
  if (item.type === 'GIFT') {
    return '赠品'
  }
  return currency(item.value)
}

function levelText(value) {
  return MEMBER_LEVELS.find(item => item.value === value)?.label || '全部会员'
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">优惠券总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>生效中</span><span class="crm-ok-text">{{ summary.active }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">累计发放</span>
        <strong class="crm-stat-value">{{ Number(summary.issued || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>待生效</span><span class="crm-muted">{{ summary.scheduled }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">累计核销</span>
        <strong class="crm-stat-value">{{ Number(summary.used || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>核销率</span><span class="crm-warn-text">{{ percent(summary.issued ? summary.used / summary.issued : 0, 1) }}</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">7 天内到期</span>
        <strong class="crm-stat-value">{{ summary.expiring || 0 }}</strong>
        <div class="crm-stat-foot"><span>需提醒会员</span><span class="crm-muted">张</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="优惠券创建已按权限收起"
      description="当前角色可查看优惠券，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="券码 / 名称 / 适用等级"
            aria-label="搜索优惠券"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">券类型</span>
          <select v-model="form.type" class="crm-select" aria-label="券类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in COUPON_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="券状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in COUPON_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.coupon?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建优惠券
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无营销维护权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载优惠券…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的优惠券"
      description="新建优惠券并配置门槛、有效期与适用会员等级。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>优惠券</th>
              <th>类型 / 面值</th>
              <th class="is-right">使用门槛</th>
              <th>适用等级</th>
              <th>状态</th>
              <th class="is-right">发放 / 核销</th>
              <th>有效期</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <span class="crm-cell-main">{{ item.name }}</span>
                <span class="crm-cell-sub">{{ item.code }}</span>
              </td>
              <td>
                <span class="crm-badge copper">{{ COUPON_TYPES.find(type => type.value === item.type)?.label || item.type }}</span>
                <span class="crm-cell-sub">{{ valueText(item) }}</span>
              </td>
              <td class="is-right crm-num">{{ item.threshold ? currency(item.threshold) : '无门槛' }}</td>
              <td>{{ levelText(item.memberLevel) }}</td>
              <td><StatusBadge kind="coupon" :value="item.status" /></td>
              <td class="is-right">
                <span class="crm-num">{{ item.issued }} / {{ item.used }}</span>
                <span class="crm-cell-sub">核销率 {{ percent(item.usedRate, 1) }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.validFrom) }} 至 {{ dateText(item.validTo) }}</span>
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
