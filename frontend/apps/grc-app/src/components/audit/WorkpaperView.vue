<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { AUDIT_WORKPAPER_STATUSES } from '../../constants'
import { dateText, integer } from '../../format'

const { client } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL', plan: 'ALL' })
const selectedId = ref('')

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (filters.plan !== 'ALL' && item.planNo !== filters.plan) return false
    if (!keyword) return true
    return `${item.paperNo} ${item.title} ${item.planNo} ${item.preparer} ${item.procedure} ${item.conclusion}`
      .toLowerCase()
      .includes(keyword)
  })
})

const plans = computed(() => [...new Set(list.items.map(item => item.planNo).filter(Boolean))])

const selected = computed(
  () => list.items.find(item => item.id === selectedId.value) || filtered.value[0] || null
)

const stats = computed(() => ({
  total: list.items.length,
  reviewed: list.items.filter(item => ['REVIEWED', 'ARCHIVED'].includes(item.status)).length,
  pending: list.items.filter(item => item.status === 'SUBMITTED').length,
  draft: list.items.filter(item => item.status === 'DRAFT').length,
  evidence: list.items.reduce((sum, item) => sum + item.evidenceCount, 0)
}))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.workpapers()
  } catch (e) {
    list.error = e.message || '审计底稿加载失败'
  } finally {
    list.loading = false
  }
}

function statusTone(status) {
  return AUDIT_WORKPAPER_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <div class="grc-stat-grid five">
      <div class="grc-stat"><span class="grc-stat-label">底稿总数</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>按审计项目归档</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已复核 / 归档</span><div class="grc-stat-value">{{ integer(stats.reviewed) }}</div><div class="grc-stat-foot"><span class="grc-ok-text">复核意见完整</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待复核</span><div class="grc-stat-value">{{ integer(stats.pending) }}</div><div class="grc-stat-foot"><span>项目经理复核</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">编制中</span><div class="grc-stat-value">{{ integer(stats.draft) }}</div><div class="grc-stat-foot"><span>现场执行阶段</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">证据附件</span><div class="grc-stat-value">{{ integer(stats.evidence) }}</div><div class="grc-stat-foot"><span>样本与截图</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="底稿编号、名称、程序、编制人或结论" aria-label="审计底稿关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">审计计划</span>
          <select v-model="filters.plan" class="grc-select" aria-label="审计底稿计划">
            <option value="ALL">全部计划</option>
            <option v-for="item in plans" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">底稿状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="审计底稿状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in AUDIT_WORKPAPER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 份</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载审计底稿…" />
    <StatusState v-else-if="list.error" state="error" title="审计底稿加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的审计底稿" description="调整计划、状态或关键词筛选后重试。" />
    <div v-else class="grc-table-wrap">
      <table class="grc-table is-wide" aria-label="审计底稿列表">
        <thead>
          <tr>
            <th>底稿</th>
            <th style="width: 104px;">审计计划</th>
            <th style="width: 78px;">索引</th>
            <th style="width: 72px;">编制</th>
            <th style="width: 72px;">复核</th>
            <th style="width: 92px;">编制日期</th>
            <th style="width: 82px;">状态</th>
            <th class="grc-cell-amount" style="width: 60px;">证据</th>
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
                <strong>{{ item.title }}</strong>
                <span class="grc-cell-sub grc-num">{{ item.paperNo }}</span>
              </div>
            </td>
            <td class="grc-cell-no">{{ item.planNo }}</td>
            <td class="grc-cell-no">{{ item.index }}</td>
            <td>{{ item.preparer }}</td>
            <td>{{ item.reviewer || '—' }}</td>
            <td>{{ dateText(item.preparedAt) }}</td>
            <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
            <td class="grc-cell-amount grc-num">{{ integer(item.evidenceCount) }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <section v-if="selected" class="grc-card grc-paper-detail">
      <header class="grc-card-head">
        <h3>{{ selected.title }}</h3>
        <StatusBadge :label="selected.statusLabel" :tone="statusTone(selected.status)" />
      </header>
      <div class="grc-card-body">
        <div class="grc-kv">
          <div class="grc-kv-item"><span class="grc-kv-label">底稿编号</span><span class="grc-kv-value grc-num">{{ selected.paperNo }}</span></div>
          <div class="grc-kv-item"><span class="grc-kv-label">索引</span><span class="grc-kv-value">{{ selected.index }}</span></div>
          <div class="grc-kv-item"><span class="grc-kv-label">审计计划</span><span class="grc-kv-value">{{ selected.planNo }}</span></div>
        </div>
        <p class="grc-form-section-title" style="margin-top: 14px;">审计程序</p>
        <div class="grc-question">{{ selected.procedure }}</div>
        <p class="grc-form-section-title" style="margin-top: 14px;">审计结论</p>
        <div v-if="selected.conclusion" class="grc-answer">{{ selected.conclusion }}</div>
        <div v-else class="grc-note">底稿尚未形成结论，待补充样本与证据后提交复核。</div>
        <div class="grc-summary-line" style="padding-top: 12px;">
          <span>编制人 <strong>{{ selected.preparer }}</strong></span>
          <span>复核人 <strong>{{ selected.reviewer || '待复核' }}</strong></span>
          <span>证据附件 <strong>{{ selected.evidenceCount }}</strong> 份</span>
          <span>编制日期 <strong>{{ dateText(selected.preparedAt) }}</strong></span>
        </div>
      </div>
    </section>
  </div>
</template>
