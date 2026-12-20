<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { POINT_TYPES } from '../../constants'
import { timeText } from '../../format'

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

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'adjust', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  type: props.filters.type || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.type = 'ALL'
  emit('reset')
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">净增积分</span>
        <strong class="crm-stat-value">{{ Number(summary.net || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>台账记录</span><span class="crm-muted">{{ summary.total }} 条</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">获得积分</span>
        <strong class="crm-stat-value crm-ok-text">+{{ Number(summary.earn || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>消费与活动</span><span class="crm-muted">入账</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">抵扣积分</span>
        <strong class="crm-stat-value crm-warn-text">-{{ Number(summary.redeem || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>抵现与权益</span><span class="crm-muted">出账</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">调整积分</span>
        <strong class="crm-stat-value">{{ Number(summary.adjust || 0) >= 0 ? '+' : '' }}{{ Number(summary.adjust || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>人工调整</span><span class="crm-muted">需审计</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">过期积分</span>
        <strong class="crm-stat-value crm-danger-text">-{{ Number(summary.expire || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>到期清零</span><span class="crm-muted">自动</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="积分调整已按权限收起"
      description="当前角色可查看积分台账，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="会员 / 来源 / 单号 / 备注"
            aria-label="搜索积分台账"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">变动类型</span>
          <select v-model="form.type" class="crm-select" aria-label="积分变动类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in POINT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.points?.visible" class="crm-btn copper" type="button" @click="emit('adjust')">
        + 调整积分
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无积分调整权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载积分台账…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的积分记录"
      description="会员消费、活动奖励、权益兑换与人工调整都会记录在积分台账。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>时间</th>
              <th>会员</th>
              <th>类型</th>
              <th class="is-right">积分变动</th>
              <th class="is-right">变动后余额</th>
              <th>来源 / 单号</th>
              <th>备注</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>{{ timeText(item.at) }}</td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.memberName }}</span>
                <span class="crm-cell-sub">{{ item.memberId }}</span>
              </td>
              <td><StatusBadge kind="points" :value="item.type" /></td>
              <td class="is-right crm-num" :class="Number(item.points) >= 0 ? 'crm-ok-text' : 'crm-danger-text'">
                {{ Number(item.points) >= 0 ? '+' : '' }}{{ Number(item.points).toLocaleString() }}
              </td>
              <td class="is-right crm-num">{{ Number(item.balance || 0).toLocaleString() }}</td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.source || '—' }}</span>
                <span class="crm-cell-sub">{{ item.refNo || '—' }}</span>
              </td>
              <td class="crm-muted">{{ item.note || '—' }}</td>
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
