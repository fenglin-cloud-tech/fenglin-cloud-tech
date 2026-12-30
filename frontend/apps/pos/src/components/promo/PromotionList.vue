<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { PROMO_STATUSES, PROMO_TYPES } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { currency, ratePercent, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true },
  stores: { type: Array, default: () => [] }
})

const emit = defineEmits(['create', 'publish', 'retry'])

const filters = reactive({ keyword: '', status: 'ALL', type: 'ALL' })

const filtered = computed(() => props.items.filter(item => {
  const keyword = filters.keyword.trim().toLowerCase()
  const matched = !keyword
    || `${item.name}${item.campaignNo}${item.description || ''}`.toLowerCase().includes(keyword)
  return matched
    && (filters.status === 'ALL' || item.status === filters.status)
    && (filters.type === 'ALL' || item.type === filters.type)
}))

const summary = computed(() => ({
  active: props.items.filter(item => item.status === 'ACTIVE').length,
  draft: props.items.filter(item => item.status === 'DRAFT').length,
  stackable: props.items.filter(item => item.status === 'ACTIVE' && item.stackable).length,
  rules: props.items.reduce((sum, item) => sum + (item.rules?.length || 0), 0)
}))

const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, ['crm:promo:write']))

function storeLabel(storeId) {
  if (!storeId) {
    return '全部门店'
  }
  return props.stores.find(store => store.id === storeId)?.name || '指定门店'
}

function ruleText(rule) {
  const parts = []
  if (rule.skuCode) {
    parts.push(`SKU ${rule.skuCode}`)
  } else {
    parts.push('全店商品')
  }
  if (Number(rule.minQuantity) > 0) {
    parts.push(`满 ${rule.minQuantity} 件`)
  }
  if (Number(rule.minAmount) > 0) {
    parts.push(`满 ${currency(rule.minAmount)}`)
  }
  if (Number(rule.discountRate) > 0) {
    parts.push(`减 ${ratePercent(rule.discountRate)}`)
  }
  if (Number(rule.reduceAmount) > 0) {
    parts.push(`减 ${currency(rule.reduceAmount)}`)
  }
  return parts.join(' · ')
}
</script>

<template>
  <section>
    <div class="pos-stat-grid">
      <div class="pos-stat">
        <span class="pos-stat-label">进行中活动</span>
        <strong class="pos-stat-value">{{ summary.active }}</strong>
        <div class="pos-stat-foot"><span>草稿待发布</span><span class="pos-warn-text">{{ summary.draft }}</span></div>
      </div>
      <div class="pos-stat">
        <span class="pos-stat-label">可叠加活动</span>
        <strong class="pos-stat-value">{{ summary.stackable }}</strong>
        <div class="pos-stat-foot"><span>与满减同享</span><span class="pos-muted">按优先级执行</span></div>
      </div>
      <div class="pos-stat">
        <span class="pos-stat-label">促销规则</span>
        <strong class="pos-stat-value">{{ summary.rules }}</strong>
        <div class="pos-stat-foot"><span>SKU 级门槛</span><span class="pos-muted">按行分摊</span></div>
      </div>
      <div class="pos-stat is-accent">
        <span class="pos-stat-label">活动总数</span>
        <strong class="pos-stat-value">{{ items.length }}</strong>
        <div class="pos-stat-foot"><span>含历史活动</span><span class="pos-muted">CNY</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="促销维护动作已按权限收起"
      description="当前角色可查看促销活动与价格试算，创建与发布入口已隐藏："
    />

    <div class="pos-toolbar">
      <div class="pos-filter-row">
        <label class="pos-field is-wide">
          <span class="pos-field-label">关键词</span>
          <input v-model="filters.keyword" class="pos-input" type="search" placeholder="活动名称 / 活动编号" />
        </label>
        <label class="pos-field">
          <span class="pos-field-label">活动类型</span>
          <select v-model="filters.type" class="pos-select">
            <option value="ALL">全部类型</option>
            <option v-for="item in PROMO_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="pos-field">
          <span class="pos-field-label">状态</span>
          <select v-model="filters.status" class="pos-select">
            <option value="ALL">全部状态</option>
            <option v-for="item in PROMO_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="pos-actions">
        <button class="pos-btn small" type="button" @click="emit('retry')">刷新</button>
        <button
          v-if="actions.create?.visible"
          class="pos-btn primary"
          type="button"
          @click="emit('create')"
        >新建促销</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载促销活动…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有符合条件的促销活动" />
    <div v-else class="pos-table-wrap">
      <table class="pos-table" style="min-width: 1120px;">
        <thead>
          <tr>
            <th>活动</th>
            <th>类型</th>
            <th>门店范围</th>
            <th class="is-right">优先级</th>
            <th>叠加</th>
            <th>生效时间</th>
            <th>规则</th>
            <th>状态</th>
            <th class="is-right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <span class="pos-cell-main">{{ item.name }}</span>
              <span class="pos-cell-sub">{{ item.campaignNo }} · {{ item.description || '无描述' }}</span>
            </td>
            <td>
              <StatusBadge :status="item.type" :label="item.typeLabel" :dictionary="PROMO_TYPES" />
            </td>
            <td>{{ storeLabel(item.storeId) }}</td>
            <td class="is-right pos-num">{{ item.priority }}</td>
            <td>
              <span class="pos-badge" :class="item.stackable ? 'ok' : 'gray'">
                {{ item.stackable ? '可叠加' : '不叠加' }}
              </span>
            </td>
            <td>
              <span class="pos-cell-sub">{{ timeText(item.startAt) }}</span>
              <span class="pos-cell-sub">至 {{ timeText(item.endAt) }}</span>
            </td>
            <td>
              <div v-if="item.rules?.length" class="pos-rule-list">
                <span v-for="rule in item.rules" :key="rule.id" class="pos-tag">{{ ruleText(rule) }}</span>
              </div>
              <span v-else class="pos-muted" style="font-size: 11px;">
                整单{{ Number(item.minAmount) > 0 ? `满 ${currency(item.minAmount)}` : '' }}
                {{ Number(item.discountRate) > 0 ? `减 ${ratePercent(item.discountRate)}` : '' }}
                {{ Number(item.reduceAmount) > 0 ? `减 ${currency(item.reduceAmount)}` : '' }}
              </span>
            </td>
            <td>
              <StatusBadge :status="item.status" :label="item.statusLabel" :dictionary="PROMO_STATUSES" />
            </td>
            <td class="is-right">
              <button
                v-if="['DRAFT', 'EXPIRED'].includes(item.status) && actions.publish?.visible"
                class="pos-link-btn"
                type="button"
                @click="emit('publish', item)"
              >发布</button>
              <span v-else class="pos-muted" style="font-size: 11px;">
                {{ item.status === 'ACTIVE' ? '已生效' : '—' }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
