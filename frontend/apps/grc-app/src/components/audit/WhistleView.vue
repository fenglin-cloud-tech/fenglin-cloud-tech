<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import { AUDIT_ISSUE_SEVERITIES, GRC_PERMISSIONS, WHISTLE_STATUSES } from '../../constants'
import { missingPermissionNotes, whistleActionState } from '../../permissions'
import { dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL', severity: 'ALL' })
const selectedId = ref('')
const advancing = ref(false)

// 后端契约只有 RECEIVED/INVESTIGATING/CLOSED：不存在「待审议」流转，INVESTIGATING/REVIEW 均直接结案
const NEXT_STATUS = {
  RECEIVED: 'INVESTIGATING',
  INVESTIGATING: 'CLOSED',
  REVIEW: 'CLOSED'
}

// 后端契约：调查发起与结案需 grc:audit:execute
const writeNote = computed(() => missingPermissionNotes(props.permissionSet, [GRC_PERMISSIONS.AUDIT_EXECUTE]))

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (filters.severity !== 'ALL' && item.severity !== filters.severity) return false
    if (!keyword) return true
    return `${item.caseNo} ${item.summary} ${item.department} ${item.investigator} ${item.findings}`
      .toLowerCase()
      .includes(keyword)
  })
})

const selected = computed(
  () => list.items.find(item => item.id === selectedId.value) || filtered.value[0] || null
)

const nextStatus = computed(() => NEXT_STATUS[selected.value?.status] || '')
const nextStatusLabel = computed(
  () => WHISTLE_STATUSES.find(item => item.value === nextStatus.value)?.label || ''
)
const advanceState = computed(() =>
  whistleActionState(selected.value, { permissionSet: props.permissionSet })
)

const stats = computed(() => ({
  total: list.items.length,
  received: list.items.filter(item => item.status === 'RECEIVED').length,
  investigating: list.items.filter(item => item.status === 'INVESTIGATING').length,
  review: list.items.filter(item => item.status === 'REVIEW').length,
  closed: list.items.filter(item => ['CLOSED', 'DISMISSED'].includes(item.status)).length
}))

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.whistleCases()
  } catch (e) {
    list.error = e.message || '举报与调查加载失败'
  } finally {
    list.loading = false
  }
}

async function submitAdvance(payload) {
  const record = await client.advanceWhistleCase(selected.value.id, {
    status: nextStatus.value,
    findings: payload.findings
  })
  advancing.value = false
  showToast(`举报调查已推进至「${record.statusLabel}」`)
  await load()
  selectedId.value = record.id
}

function statusTone(status) {
  return WHISTLE_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

function severityTone(severity) {
  return AUDIT_ISSUE_SEVERITIES.find(item => item.value === severity)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="调查推进入口已禁用，举报台账仍可查看。" />

    <div class="grc-stat-grid five">
      <div class="grc-stat"><span class="grc-stat-label">举报受理</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>热线 / 邮箱 / 来信 / 在线</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待立案</span><div class="grc-stat-value">{{ integer(stats.received) }}</div><div class="grc-stat-foot"><span>初步核实中</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">调查中</span><div class="grc-stat-value">{{ integer(stats.investigating) }}</div><div class="grc-stat-foot"><span>调查组推进</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待审议</span><div class="grc-stat-value">{{ integer(stats.review) }}</div><div class="grc-stat-foot"><span>提交合规委员会</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已结案</span><div class="grc-stat-value">{{ integer(stats.closed) }}</div><div class="grc-stat-foot"><span class="grc-ok-text">结论与整改归档</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="案件编号、摘要、部门、调查人或结论" aria-label="举报案件关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">严重程度</span>
          <select v-model="filters.severity" class="grc-select" aria-label="举报严重程度">
            <option value="ALL">全部程度</option>
            <option v-for="item in AUDIT_ISSUE_SEVERITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">调查状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="举报调查状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in WHISTLE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 件</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载举报与调查…" />
    <StatusState v-else-if="list.error" state="error" title="举报台账加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的举报案件" description="调整状态、严重程度或关键词筛选后重试。" />
    <div v-else class="grc-party-layout">
      <section class="grc-card">
        <header class="grc-card-head"><h2>举报与调查</h2><span class="grc-head-note">举报人信息严格保密</span></header>
        <div class="grc-card-body" style="padding: 0;">
          <div style="overflow-x: auto;">
            <table class="grc-table is-wide" aria-label="举报与调查列表">
              <thead>
                <tr>
                  <th>案件</th>
                  <th style="width: 86px;">类别</th>
                  <th style="width: 82px;">渠道</th>
                  <th style="width: 62px;">匿名</th>
                  <th style="width: 108px;">涉及部门</th>
                  <th style="width: 96px;">受理日期</th>
                  <th style="width: 82px;">状态</th>
                  <th style="width: 76px;">调查人</th>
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
                      <strong>{{ item.categoryLabel }}</strong>
                      <span class="grc-cell-sub grc-num">{{ item.caseNo }}</span>
                    </div>
                  </td>
                  <td>{{ item.categoryLabel }}</td>
                  <td>{{ item.channelLabel }}</td>
                  <td>{{ item.anonymous ? '匿名' : '实名' }}</td>
                  <td>{{ item.department }}</td>
                  <td>{{ dateText(item.reportedAt) }}</td>
                  <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
                  <td>{{ item.investigator || '待指派' }}</td>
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
              <h3>{{ selected.caseNo }} · {{ selected.categoryLabel }}</h3>
              <span class="grc-party-code">{{ selected.channelLabel }} · {{ selected.anonymous ? '匿名举报' : '实名举报' }}</span>
            </div>
            <StatusBadge :label="selected.statusLabel" :tone="statusTone(selected.status)" />
          </div>
          <div class="grc-party-contact">
            <div>严重程度：<strong>{{ selected.severityLabel }}</strong></div>
            <div>涉及部门：{{ selected.department }}</div>
            <div>调查人：{{ selected.investigator || '待指派' }}</div>
            <div>受理日期：{{ dateText(selected.reportedAt) }}</div>
          </div>
          <p class="grc-form-section-title" style="margin-top: 14px;">举报摘要</p>
          <div class="grc-question">{{ selected.summary }}</div>
          <p class="grc-form-section-title" style="margin-top: 14px;">调查进展</p>
          <div v-if="selected.findings" class="grc-answer">{{ selected.findings }}</div>
          <div v-else class="grc-note">尚未形成调查结论，待完成证据收集与约谈。</div>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>{{ selected.protection }}</span>
          </div>
          <button
            class="grc-btn primary"
            type="button"
            style="margin-top: 14px; width: 100%;"
            :disabled="!advanceState.advance.visible || !advanceState.advance.allowed"
            :title="advanceState.advance.reason"
            @click="advancing = true"
          >
            推进至{{ nextStatusLabel || '下一阶段' }}
          </button>
          <span v-if="!advanceState.advance.allowed" class="grc-action-reason">{{ advanceState.advance.reason }}</span>
        </section>
      </aside>
    </div>

    <RecordDialog
      v-if="advancing && selected"
      title="推进举报调查"
      :description="`当前「${selected.statusLabel}」，推进后进入「${nextStatusLabel}」。`"
      :fields="[{ key: 'findings', label: '调查进展 / 结论', type: 'textarea', required: true, placeholder: '记录证据收集、约谈情况与处理建议' }]"
      :summary="[
        { label: '案件', value: selected.caseNo },
        { label: '当前状态', value: selected.statusLabel },
        { label: '目标状态', value: nextStatusLabel }
      ]"
      submit-text="确认推进"
      :submit-handler="submitAdvance"
      @close="advancing = false"
      @submitted="advancing = false"
    />
  </div>
</template>
