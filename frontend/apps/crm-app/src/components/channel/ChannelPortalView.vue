<script setup>
import { computed } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { DEALER_LEVELS, metaOf } from '../../constants'
import { compactCurrency, currency, dateText } from '../../format'

const props = defineProps({
  data: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry'])

const summary = computed(() => props.data?.summary || null)
const dealers = computed(() => props.data?.dealers || [])
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载渠道门户数据…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="summary">
      <div class="crm-stat-grid cols-6">
        <div class="crm-stat">
          <span class="crm-stat-label">门户经销商</span>
          <strong class="crm-stat-value">{{ summary.activeDealers }} / {{ summary.dealers }}</strong>
          <div class="crm-stat-foot"><span>合作中 / 全部</span><span class="crm-ok-text">在线</span></div>
        </div>
        <div class="crm-stat">
          <span class="crm-stat-label">门户账号</span>
          <strong class="crm-stat-value">{{ summary.portalUsers }}</strong>
          <div class="crm-stat-foot"><span>经销商侧用户</span><span class="crm-muted">个</span></div>
        </div>
        <div class="crm-stat">
          <span class="crm-stat-label">本月渠道订单</span>
          <strong class="crm-stat-value">{{ summary.monthlyOrders }}</strong>
          <div class="crm-stat-foot"><span>本月销售额</span><span class="crm-muted">{{ compactCurrency(summary.monthlySales) }}</span></div>
        </div>
        <div class="crm-stat is-accent">
          <span class="crm-stat-label">渠道库存金额</span>
          <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.inventoryValue) }}</strong>
          <div class="crm-stat-foot"><span>门户可见</span><span class="crm-muted">CNY</span></div>
        </div>
        <div class="crm-stat">
          <span class="crm-stat-label">待结返利</span>
          <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.rebatePending) }}</strong>
          <div class="crm-stat-foot"><span>门户对账</span><span class="crm-warn-text">待确认</span></div>
        </div>
        <div class="crm-stat">
          <span class="crm-stat-label">协同服务工单</span>
          <strong class="crm-stat-value">{{ summary.openTickets }}</strong>
          <div class="crm-stat-foot"><span>在办</span><span class="crm-muted">售后协同</span></div>
        </div>
      </div>

      <div class="crm-card" style="margin-top: 18px;">
        <div class="crm-card-head">
          <div class="crm-card-title">渠道门户数据 <em>{{ dealers.length }} 家</em></div>
          <span class="crm-muted" style="font-size: 11px;">门户登录、订单、返利、库存与售后协同</span>
        </div>
        <div class="crm-card-body">
          <div v-if="dealers.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 940px;">
              <thead>
                <tr>
                  <th>经销商</th>
                  <th>等级</th>
                  <th>状态</th>
                  <th class="is-right">门户账号</th>
                  <th>最近登录</th>
                  <th class="is-right">本月订单 / 销售额</th>
                  <th class="is-right">待结返利</th>
                  <th class="is-right">库存金额</th>
                  <th class="is-right">在办工单</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in dealers" :key="item.dealerId">
                  <td>
                    <span class="crm-cell-main">{{ item.dealerName }}</span>
                    <span class="crm-cell-sub">{{ item.dealerId }}</span>
                  </td>
                  <td><span class="crm-badge" :class="metaOf(DEALER_LEVELS, item.level).tone">{{ metaOf(DEALER_LEVELS, item.level).label }}</span></td>
                  <td><StatusBadge kind="dealer" :value="item.status" /></td>
                  <td class="is-right crm-num">{{ item.portalUsers }}</td>
                  <td>{{ dateText(item.lastLoginAt) }}</td>
                  <td class="is-right">
                    <span class="crm-num">{{ item.monthlyOrders }}</span>
                    <span class="crm-cell-sub">{{ currency(item.monthlySales) }}</span>
                  </td>
                  <td class="is-right crm-num">{{ currency(item.rebatePending) }}</td>
                  <td class="is-right crm-num">{{ currency(item.inventoryValue) }}</td>
                  <td class="is-right crm-num">{{ item.openTickets }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-else state="empty" title="暂无门户数据" description="经销商准入通过并开通门户账号后展示。" />
        </div>
      </div>
    </template>
  </section>
</template>
