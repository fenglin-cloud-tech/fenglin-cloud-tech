<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { MEMBER_LEVELS, SEGMENT_STATUSES } from '../../constants'
import { currency, dateText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  summary: { type: Object, default: null },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'reset', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  emit('reset')
}

function levelText(value) {
  return MEMBER_LEVELS.find(item => item.value === value)?.label || value
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">客群数量</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>启用中</span><span class="crm-ok-text">{{ summary.active }}</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">覆盖会员</span>
        <strong class="crm-stat-value">{{ Number(summary.memberCount || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>跨客群人次</span><span class="crm-muted">去重前</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">平均客群规模</span>
        <strong class="crm-stat-value">{{ summary.avgSize }}</strong>
        <div class="crm-stat-foot"><span>人 / 客群</span><span class="crm-muted">当前</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">规则维度</span>
        <strong class="crm-stat-value">5</strong>
        <div class="crm-stat-foot"><span>等级 / 标签 / 区域 / 消费 / 活跃</span><span class="crm-muted">组合</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="客群创建已按权限收起"
      description="当前角色可查看客群规则，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="客群名称 / 编号 / 描述 / 负责人"
            aria-label="搜索客群"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="客群状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in SEGMENT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.segment?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建客群
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无营销维护权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载客群分群…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的客群"
      description="按会员等级、标签、区域、累计消费与活跃天数组合圈选客群。"
    />
    <div v-else class="crm-360-grid">
      <div v-for="item in items" :key="item.id" class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ item.name }}
            <StatusBadge kind="segment" :value="item.status" />
          </div>
          <span class="crm-cell-no">{{ item.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr)); margin-bottom: 10px;">
            <div class="crm-stat">
              <span class="crm-stat-label">覆盖会员</span>
              <strong class="crm-stat-value">{{ item.memberCount }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">负责人</span>
              <strong class="crm-stat-value" style="font-size: 15px;">{{ item.owner || '—' }}</strong>
            </div>
          </div>
          <p class="crm-muted" style="margin: 0 0 8px; font-size: 11.5px;">{{ item.description }}</p>
          <div class="crm-tags">
            <span v-if="item.criteria?.text" class="crm-tag">{{ item.criteria.text }}</span>
            <span v-for="level in item.criteria?.levels || []" :key="level" class="crm-tag">{{ levelText(level) }}</span>
            <span v-for="tag in item.criteria?.tags || []" :key="tag" class="crm-tag">{{ tag }}</span>
            <span v-for="region in item.criteria?.regions || []" :key="region" class="crm-tag">{{ region }}</span>
            <span v-if="item.criteria?.minSpend" class="crm-tag">消费 ≥ {{ currency(item.criteria.minSpend) }}</span>
            <span v-if="item.criteria?.lastActiveDays" class="crm-tag">近 {{ item.criteria.lastActiveDays }} 天活跃</span>
          </div>
          <p class="crm-muted" style="margin: 9px 0 0; font-size: 10.5px;">
            更新于 {{ dateText(item.updatedAt) }}
          </p>
        </div>
      </div>
    </div>
  </section>
</template>
