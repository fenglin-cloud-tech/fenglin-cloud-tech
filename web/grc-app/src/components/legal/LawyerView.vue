<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { LAWYER_STATUSES } from '../../constants'
import { currency, dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL' })
const selectedId = ref('')

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (!keyword) return true
    return `${item.name} ${item.firm} ${item.licenseNo} ${item.specialty.join(' ')} ${item.partner}`
      .toLowerCase()
      .includes(keyword)
  })
})

const selected = computed(
  () => list.items.find(item => item.id === selectedId.value) || filtered.value[0] || null
)

const stats = computed(() => ({
  total: list.items.length,
  active: list.items.filter(item => item.status === 'ACTIVE').length,
  cases: list.items.reduce((sum, item) => sum + item.caseCount, 0),
  avgRate: list.items.length
    ? Math.round(list.items.reduce((sum, item) => sum + item.hourlyRate, 0) / list.items.length)
    : 0
}))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.lawyers()
  } catch (e) {
    list.error = e.message || '律师与律所名册加载失败'
  } finally {
    list.loading = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="grc-stat-grid three">
      <div class="grc-stat">
        <span class="grc-stat-label">合作律所 / 律师</span>
        <div class="grc-stat-value">{{ integer(stats.total) }}</div>
        <div class="grc-stat-foot"><span>合作中 {{ integer(stats.active) }} 位</span><span class="grc-muted">法务部统一准入</span></div>
      </div>
      <div class="grc-stat">
        <span class="grc-stat-label">在办代理案件</span>
        <div class="grc-stat-value">{{ integer(stats.cases) }}</div>
        <div class="grc-stat-foot"><span>含诉讼、仲裁与调查</span><span class="grc-muted">按承办律师统计</span></div>
      </div>
      <div class="grc-stat">
        <span class="grc-stat-label">平均小时费率</span>
        <div class="grc-stat-value is-currency">{{ currency(stats.avgRate) }}</div>
        <div class="grc-stat-foot"><span>按合作律师加权</span><span class="grc-muted">年度评价复核</span></div>
      </div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="律师、律所、执业证号或专长" aria-label="律师关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">合作状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="律师合作状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in LAWYER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 位律师</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载外聘律师名册…" />
    <StatusState v-else-if="list.error" state="error" title="律师名册加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的律师" description="调整关键词或合作状态筛选后重试。" />
    <div v-else class="grc-party-layout">
      <section class="grc-card">
        <header class="grc-card-head"><h2>外聘律师与律所</h2><span class="grc-head-note">准入、专长与费率</span></header>
        <div class="grc-card-body" style="padding: 0;">
          <div style="overflow-x: auto;">
            <table class="grc-table is-wide" aria-label="律师名册">
              <thead>
                <tr>
                  <th style="width: 220px;">律师 / 律所</th>
                  <th style="width: 168px;">专长领域</th>
                  <th class="grc-cell-amount" style="width: 96px;">小时费率</th>
                  <th class="grc-cell-amount" style="width: 70px;">案件</th>
                  <th style="width: 78px;">评分</th>
                  <th style="width: 92px;">状态</th>
                  <th style="width: 92px;">对接人</th>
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
                    <div class="grc-cell-main">
                      <strong>{{ item.name }}</strong>
                      <span class="grc-cell-sub">{{ item.firm }}</span>
                    </div>
                  </td>
                  <td>{{ item.specialty.slice(0, 2).join('、') || '—' }}</td>
                  <td class="grc-cell-amount grc-num">{{ currency(item.hourlyRate) }}</td>
                  <td class="grc-cell-amount grc-num">{{ integer(item.caseCount) }}</td>
                  <td class="grc-num">{{ item.rating }} / 5</td>
                  <td><StatusBadge :label="item.statusLabel" :tone="item.status === 'ACTIVE' ? 'ok' : item.status === 'REVIEW' ? 'warn' : 'gray'" /></td>
                  <td>{{ item.partner || '—' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <aside v-if="selected" class="grc-party-side">
        <section class="grc-card grc-party-profile">
          <div style="display: flex; align-items: flex-start; justify-content: space-between; gap: 10px;">
            <div>
              <h3>{{ selected.name }}</h3>
              <span class="grc-party-code">{{ selected.firm }}</span>
            </div>
            <StatusBadge :label="selected.statusLabel" :tone="selected.status === 'ACTIVE' ? 'ok' : selected.status === 'REVIEW' ? 'warn' : 'gray'" />
          </div>
          <div class="grc-party-contact">
            <div>执业证号：<strong>{{ selected.licenseNo }}</strong></div>
            <div>联系电话：{{ selected.phone || '—' }}</div>
            <div>电子邮箱：{{ selected.email || '—' }}</div>
            <div>对接人：{{ selected.partner || '—' }}</div>
            <div>合作起始：{{ dateText(selected.since) }}</div>
          </div>
          <div class="grc-party-stats">
            <div><span>代理案件</span><strong>{{ integer(selected.caseCount) }} 件</strong></div>
            <div><span>服务评分</span><strong>{{ selected.rating }} / 5</strong></div>
            <div><span>小时费率</span><strong>{{ currency(selected.hourlyRate) }}</strong></div>
            <div><span>专长领域</span><strong style="font-size: 12px;">{{ selected.specialty.join('、') || '—' }}</strong></div>
          </div>
          <p class="grc-template-desc" style="margin-top: 12px;">{{ selected.remark || '暂无合作备注' }}</p>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>外聘律师须完成年度服务质量评价，重大案件实行双人复核与费率封顶。</span>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>
