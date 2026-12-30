<script setup>
import { computed, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { PARTY_TYPES } from '../constants'
import { compactCurrency, currency, dateText, integer } from '../format'

const props = defineProps({
  parties: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry'])

const keyword = ref('')
const type = ref('ALL')
const status = ref('ALL')
const selectedId = ref(props.parties[0]?.id || '')

watch(
  () => props.parties,
  list => {
    if (!selectedId.value && list.length) {
      selectedId.value = list[0].id
    }
  }
)

const filtered = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.parties.filter(item => {
    if (type.value !== 'ALL' && item.type !== type.value) {
      return false
    }
    if (status.value !== 'ALL' && item.status !== status.value) {
      return false
    }
    if (!text) {
      return true
    }
    return `${item.name} ${item.shortName} ${item.code} ${item.contact} ${item.creditCode}`
      .toLowerCase()
      .includes(text)
  })
})

const selected = computed(
  () => props.parties.find(item => item.id === selectedId.value) || filtered.value[0] || null
)
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载相对方档案…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="相对方加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="grc-toolbar">
      <div class="grc-filter-row">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input
            v-model="keyword"
            class="grc-input"
            type="search"
            placeholder="相对方名称、编码、联系人或信用代码"
            aria-label="相对方关键词"
          />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">相对方类型</span>
          <select v-model="type" class="grc-select" aria-label="相对方类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in PARTY_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">合作状态</span>
          <select v-model="status" class="grc-select" aria-label="合作状态">
            <option value="ALL">全部状态</option>
            <option value="ACTIVE">合作中</option>
            <option value="WATCH">重点关注</option>
            <option value="BLACKLIST">黑名单</option>
          </select>
        </label>
        <div class="grc-toolbar-right">
          <span class="grc-muted" style="font-size: 11px;">共 {{ integer(filtered.length) }} 家相对方</span>
        </div>
      </div>
    </section>

    <StatusState
      v-if="!filtered.length"
      state="empty"
      title="没有匹配的相对方"
      description="调整关键词或类型筛选后重试。"
    />
    <div v-else class="grc-party-layout">
      <section class="grc-card">
        <header class="grc-card-head">
          <h2>相对方名录</h2>
          <span class="grc-head-note">按合作金额与合同数量综合排序</span>
        </header>
        <div class="grc-card-body" style="padding: 0;">
          <div style="overflow-x: auto;">
            <table class="grc-table" aria-label="相对方名录">
              <thead>
                <tr>
                  <th>相对方名称</th>
                  <th style="width: 80px;">类型</th>
                  <th style="width: 92px;">联系人</th>
                  <th style="width: 88px;">合作状态</th>
                  <th class="grc-cell-amount" style="width: 64px;">合同数</th>
                  <th class="grc-cell-amount" style="width: 120px;">合作金额</th>
                  <th style="width: 104px;">最近合作</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="item in filtered"
                  :key="item.id"
                  class="is-clickable"
                  :style="selected?.id === item.id ? 'background: #fbf7ef;' : ''"
                  @click="selectedId = item.id"
                >
                  <td>
                    <span class="grc-party-name">{{ item.name }}</span>
                    <span class="grc-party-code">{{ item.code }} · {{ item.level }} 级 · {{ item.creditCode || '未登记信用代码' }}</span>
                  </td>
                  <td>{{ item.typeLabel }}</td>
                  <td>{{ item.contact || '—' }}</td>
                  <td><StatusBadge :value="item.status" kind="party" /></td>
                  <td class="grc-cell-amount grc-num">{{ integer(item.contractCount) }}</td>
                  <td class="grc-cell-amount grc-num">{{ compactCurrency(item.totalAmount) }}</td>
                  <td>{{ dateText(item.lastContractAt) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <aside class="grc-party-side">
        <section v-if="selected" class="grc-card grc-party-profile">
          <div style="display: flex; align-items: flex-start; justify-content: space-between; gap: 10px;">
            <div>
              <h3>{{ selected.name }}</h3>
              <span class="grc-party-code">{{ selected.code }} · {{ selected.typeLabel }}</span>
            </div>
            <StatusBadge :value="selected.status" kind="party" />
          </div>
          <div class="grc-party-contact">
            <div>联系人：<strong>{{ selected.contact || '—' }}</strong></div>
            <div>电话：{{ selected.phone || '—' }}</div>
            <div>邮箱：{{ selected.email || '—' }}</div>
            <div>地址：{{ selected.address || '—' }}</div>
            <div>信用代码：{{ selected.creditCode || '—' }}</div>
          </div>
          <div class="grc-party-stats">
            <div>
              <span>累计合同</span>
              <strong>{{ integer(selected.contractCount) }} 份</strong>
            </div>
            <div>
              <span>执行中合同</span>
              <strong>{{ integer(selected.activeContractCount) }} 份</strong>
            </div>
            <div>
              <span>合作金额</span>
              <strong style="font-size: 12px;">{{ currency(selected.totalAmount) }}</strong>
            </div>
            <div>
              <span>合作等级</span>
              <strong>{{ selected.level }} 级</strong>
            </div>
          </div>
          <p class="grc-template-desc" style="margin-top: 12px;">{{ selected.remark || '暂无合作备注' }}</p>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>相对方准入资料、资质证照与信用评级由供应商主数据统一维护，合同起草时自动带出。</span>
          </div>
        </section>
      </aside>
    </div>
  </template>
</template>
