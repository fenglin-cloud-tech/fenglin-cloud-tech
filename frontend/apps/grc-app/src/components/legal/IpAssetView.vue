<script setup>
import { computed, inject, onMounted, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { IP_STATUSES, IP_TYPES } from '../../constants'
import { dateText, integer } from '../../format'

const { client } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL', type: 'ALL' })

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (filters.type !== 'ALL' && item.type !== filters.type) return false
    if (!keyword) return true
    return `${item.ipNo} ${item.name} ${item.applicationNo} ${item.ownerDept} ${item.inventors}`
      .toLowerCase()
      .includes(keyword)
  })
})

const stats = computed(() => ({
  total: list.items.length,
  granted: list.items.filter(item => item.status === 'GRANTED').length,
  pending: list.items.filter(item => item.status === 'PENDING').length,
  expiring: list.items.filter(item => item.status === 'EXPIRED').length,
  fee: list.items.reduce((sum, item) => sum + item.annualFee, 0)
}))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.ipAssets()
  } catch (e) {
    list.error = e.message || '知识产权台账加载失败'
  } finally {
    list.loading = false
  }
}

function statusTone(status) {
  return IP_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <div class="grc-stat-grid five">
      <div class="grc-stat"><span class="grc-stat-label">知识产权总数</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>专利 / 商标 / 著作权</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已授权</span><div class="grc-stat-value">{{ integer(stats.granted) }}</div><div class="grc-stat-foot"><span>持续维护年费</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">审查中</span><div class="grc-stat-value">{{ integer(stats.pending) }}</div><div class="grc-stat-foot"><span>待答复审查意见</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已失效</span><div class="grc-stat-value">{{ integer(stats.expiring) }}</div><div class="grc-stat-foot"><span>需评估是否恢复</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">年度年费</span><div class="grc-stat-value is-currency">{{ integer(stats.fee) }}</div><div class="grc-stat-foot"><span>元 / 年</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="编号、名称、申请号、部门或发明人" aria-label="知识产权关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">类型</span>
          <select v-model="filters.type" class="grc-select" aria-label="知识产权类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in IP_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">法律状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="知识产权状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in IP_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 项</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载知识产权台账…" />
    <StatusState v-else-if="list.error" state="error" title="知识产权台账加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的知识产权" description="调整类型、状态或关键词筛选后重试。" />
    <div v-else class="grc-table-wrap">
      <table class="grc-table is-wider" aria-label="知识产权台账">
        <thead>
          <tr>
            <th>名称</th>
            <th style="width: 92px;">类型</th>
            <th style="width: 116px;">归属部门</th>
            <th style="width: 132px;">申请号</th>
            <th style="width: 96px;">申请日期</th>
            <th style="width: 96px;">授权日期</th>
            <th style="width: 96px;">到期日期</th>
            <th style="width: 82px;">状态</th>
            <th class="grc-cell-amount" style="width: 82px;">年费</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <div class="grc-cell-main">
                <strong>{{ item.name }}</strong>
                <span class="grc-cell-sub grc-num">{{ item.ipNo }} · {{ item.inventors || '—' }}</span>
              </div>
            </td>
            <td>{{ item.typeLabel }}</td>
            <td>{{ item.ownerDept }}</td>
            <td class="grc-cell-no">{{ item.applicationNo || '—' }}</td>
            <td>{{ dateText(item.applicationDate) }}</td>
            <td>{{ dateText(item.grantedDate) }}</td>
            <td>{{ dateText(item.expireDate) }}</td>
            <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
            <td class="grc-cell-amount grc-num">{{ item.annualFee ? integer(item.annualFee) : '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
