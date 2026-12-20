<script setup>
import { computed, inject, onMounted, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { AUDIT_CONTROL_STATUSES } from '../../constants'
import { dateText, integer } from '../../format'

const { client } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL', process: 'ALL' })

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (filters.process !== 'ALL' && item.process !== filters.process) return false
    if (!keyword) return true
    return `${item.controlNo} ${item.name} ${item.process} ${item.owner} ${item.objective} ${item.deficiency}`
      .toLowerCase()
      .includes(keyword)
  })
})

const processes = computed(() => [...new Set(list.items.map(item => item.process))])

const stats = computed(() => ({
  total: list.items.length,
  key: list.items.filter(item => item.keyControl).length,
  effective: list.items.filter(item => item.status === 'EFFECTIVE').length,
  risk: list.items.filter(item => ['WATCH', 'INEFFECTIVE'].includes(item.status)).length,
  pending: list.items.filter(item => item.status === 'PENDING').length
}))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.auditControls()
  } catch (e) {
    list.error = e.message || '内控流程与控制点加载失败'
  } finally {
    list.loading = false
  }
}

function statusTone(status) {
  return AUDIT_CONTROL_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <div class="grc-stat-grid five">
      <div class="grc-stat"><span class="grc-stat-label">控制点总数</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>覆盖核心流程</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">关键控制点</span><div class="grc-stat-value">{{ integer(stats.key) }}</div><div class="grc-stat-foot"><span>纳入年度测试</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">运行有效</span><div class="grc-stat-value">{{ integer(stats.effective) }}</div><div class="grc-stat-foot"><span class="grc-ok-text">测试结论有效</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">需关注 / 失效</span><div class="grc-stat-value">{{ integer(stats.risk) }}</div><div class="grc-stat-foot"><span class="grc-danger-text">已开具审计问题</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待测试</span><div class="grc-stat-value">{{ integer(stats.pending) }}</div><div class="grc-stat-foot"><span>本季度待执行</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="编号、控制点、流程、责任人或缺陷" aria-label="控制点关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">业务流程</span>
          <select v-model="filters.process" class="grc-select" aria-label="控制点流程">
            <option value="ALL">全部流程</option>
            <option v-for="item in processes" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">测试结论</span>
          <select v-model="filters.status" class="grc-select" aria-label="控制点状态">
            <option value="ALL">全部结论</option>
            <option v-for="item in AUDIT_CONTROL_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 个控制点</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载内控流程与控制点…" />
    <StatusState v-else-if="list.error" state="error" title="控制点加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的控制点" description="调整流程、结论或关键词筛选后重试。" />
    <div v-else class="grc-table-wrap">
      <table class="grc-table is-wider" aria-label="内控流程与关键控制点">
        <thead>
          <tr>
            <th>控制点</th>
            <th style="width: 110px;">业务流程</th>
            <th style="width: 62px;">类型</th>
            <th style="width: 68px;">频率</th>
            <th style="width: 126px;">责任人</th>
            <th style="width: 58px;">关键</th>
            <th style="width: 82px;">结论</th>
            <th style="width: 96px;">最近测试</th>
            <th class="grc-cell-amount" style="width: 64px;">证据</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <div class="grc-cell-main">
                <strong>{{ item.name }}</strong>
                <span class="grc-cell-sub">{{ item.controlNo }} · {{ item.objective }}</span>
                <span v-if="item.deficiency" class="grc-cell-sub" :class="{ 'is-urgent': item.status === 'INEFFECTIVE' }">缺陷说明：{{ item.deficiency }}</span>
              </div>
            </td>
            <td>{{ item.process }}</td>
            <td>{{ item.typeLabel }}</td>
            <td>{{ item.frequency }}</td>
            <td>{{ item.owner }}</td>
            <td>{{ item.keyControl ? '是' : '否' }}</td>
            <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
            <td>{{ dateText(item.lastTestedAt) }}</td>
            <td class="grc-cell-amount grc-num">{{ integer(item.evidenceCount) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
