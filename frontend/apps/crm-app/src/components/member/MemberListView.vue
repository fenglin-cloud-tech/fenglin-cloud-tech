<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { MEMBER_LEVELS, MEMBER_STATUSES } from '../../constants'
import { compactCurrency, currency, dateText, timeText } from '../../format'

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

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  level: props.filters.level || 'ALL',
  status: props.filters.status || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.level = 'ALL'
  form.status = 'ALL'
  emit('reset')
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">会员总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>活跃会员</span><span class="crm-ok-text">{{ summary.active }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">高等级会员</span>
        <strong class="crm-stat-value">{{ summary.highLevel }}</strong>
        <div class="crm-stat-foot"><span>黄金 / 铂金</span><span class="crm-muted">重点维护</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">会员累计消费</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.totalSpend) }}</strong>
        <div class="crm-stat-foot"><span>客均</span><span class="crm-muted">{{ currency(summary.avgSpend) }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">积分余额</span>
        <strong class="crm-stat-value">{{ summary.points.toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>可兑换权益</span><span class="crm-muted">实时</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">沉默会员</span>
        <strong class="crm-stat-value">{{ summary.inactive }}</strong>
        <div class="crm-stat-foot"><span>活跃 {{ summary.active }}</span><span class="crm-muted">契约仅 ACTIVE / INACTIVE</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="会员操作已按权限收起"
      description="当前角色可查看会员档案，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="会员姓名 / 手机号 / 编号 / 负责人"
            aria-label="搜索会员"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">会员等级</span>
          <select v-model="form.level" class="crm-select" aria-label="会员等级">
            <option value="ALL">全部等级</option>
            <option v-for="item in MEMBER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">会员状态</span>
          <select v-model="form.status" class="crm-select" aria-label="会员状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in MEMBER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.create?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建会员
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无会员维护权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载会员档案…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的会员"
      description="新建会员或调整筛选条件后查看会员档案、积分与营销参与情况。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>会员</th>
              <th>等级 / 状态</th>
              <th>联系方式</th>
              <th class="is-right">积分余额</th>
              <th class="is-right">累计消费</th>
              <th>订单 / 活动</th>
              <th>最近活跃</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.name }}</span>
                </button>
                <span class="crm-cell-sub">{{ item.no }} · {{ item.owner || '—' }}</span>
              </td>
              <td>
                <StatusBadge kind="memberLevel" :value="item.level" />
                <span style="margin-left: 4px;"><StatusBadge kind="member" :value="item.status" /></span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.phone }}</span>
                <span class="crm-cell-sub">{{ item.region || '—' }}</span>
              </td>
              <td class="is-right"><span class="crm-num">{{ Number(item.points || 0).toLocaleString() }}</span></td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.totalSpend) }}</span>
                <span class="crm-cell-sub">近 {{ item.orderCount }} 单</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.orderCount }} 单 / {{ item.campaignCount }} 活动</span>
                <span class="crm-cell-sub">转化 {{ item.convertedCampaignCount }} 次</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.lastActiveAt) }}</span>
                <span class="crm-cell-sub">{{ timeText(item.lastActiveAt).slice(11) }}</span>
              </td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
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
    </template>
  </section>
</template>
