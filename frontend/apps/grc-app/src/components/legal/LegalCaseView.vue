<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import {
  GRC_PERMISSIONS,
  LEGAL_CASE_STAGES,
  LEGAL_CASE_STAGE_MAP,
  LEGAL_CASE_TYPES
} from '../../constants'
import { legalCaseActionState, missingPermissionNotes } from '../../permissions'
import { compactCurrency, currency, dateText, integer, timelineTime } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast, userName } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', stage: 'ALL', type: 'ALL' })
const detail = reactive({ id: '', record: null, loading: false, error: '' })
const advancing = ref(false)

const writeNote = computed(() =>
  // 后端契约：阶段推进需 grc:legal:write，结案需 grc:legal:close
  missingPermissionNotes(props.permissionSet, [
    GRC_PERMISSIONS.LEGAL_WRITE,
    GRC_PERMISSIONS.LEGAL_CLOSE
  ])
)

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.stage !== 'ALL' && item.stage !== filters.stage) return false
    if (filters.type !== 'ALL' && item.type !== filters.type) return false
    if (!keyword) return true
    return `${item.caseNo} ${item.title} ${item.counterparty} ${item.court} ${item.owner}`
      .toLowerCase()
      .includes(keyword)
  })
})

const stats = computed(() => {
  const items = list.items
  return {
    total: items.length,
    open: items.filter(item => item.stage !== 'CLOSED').length,
    high: items.filter(item => ['HIGH', 'CRITICAL'].includes(item.risk) && item.stage !== 'CLOSED').length,
    hearing: items.filter(item => item.nextHearingDate).length,
    amount: items.filter(item => item.stage !== 'CLOSED').reduce((sum, item) => sum + item.amount, 0)
  }
})

const advanceState = computed(() => legalCaseActionState(detail.record, { permissionSet: props.permissionSet }))

function stageTone(stage) {
  return LEGAL_CASE_STAGE_MAP[stage]?.tone || 'gray'
}

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.legalCases()
  } catch (e) {
    list.error = e.message || '案件列表加载失败'
  } finally {
    list.loading = false
  }
}

async function openDetail(id) {
  detail.id = id
  detail.loading = true
  detail.error = ''
  try {
    detail.record = await client.legalCase(id)
  } catch (e) {
    detail.record = null
    detail.error = e.message || '案件详情加载失败'
  } finally {
    detail.loading = false
  }
}

function backToList() {
  detail.id = ''
  detail.record = null
  detail.error = ''
}

function startAdvance() {
  advancing.value = true
}

async function submitAdvance(payload) {
  const result = await client.advanceLegalCase(detail.id, {
    stage: advanceState.value.nextStage,
    comment: payload.comment,
    operator: userName || '当前用户'
  })
  advancing.value = false
  showToast(`案件已推进至「${result.stageLabel}」`)
  await load()
  await openDetail(detail.id)
}

onMounted(async () => {
  await load()
  const caseId = new URLSearchParams(window.location.search).get('case')
  if (caseId && list.items.some(item => item.id === caseId)) {
    openDetail(caseId)
  }
})
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="阶段推进入口已禁用，案件台账仍可查看。" />

    <div class="grc-stat-grid three">
      <div class="grc-stat">
        <span class="grc-stat-label">在办案件</span>
        <div class="grc-stat-value">{{ integer(stats.open) }}<span class="grc-muted" style="font-size: 12px;"> / {{ integer(stats.total) }}</span></div>
        <div class="grc-stat-foot"><span>重大风险 {{ integer(stats.high) }} 件</span><span class="grc-stat-trend">全生命周期</span></div>
      </div>
      <div class="grc-stat">
        <span class="grc-stat-label">待开庭 / 待裁决</span>
        <div class="grc-stat-value">{{ integer(stats.hearing) }}</div>
        <div class="grc-stat-foot"><span>已排期案件</span><span class="grc-muted">含仲裁与执行听证</span></div>
      </div>
      <div class="grc-stat">
        <span class="grc-stat-label">在办标的额</span>
        <div class="grc-stat-value is-currency">{{ compactCurrency(stats.amount) }}</div>
        <div class="grc-stat-foot"><span>争议金额合计</span><span class="grc-muted">不含已结案</span></div>
      </div>
    </div>

    <template v-if="detail.id">
      <div class="grc-back-line">
        <button class="grc-link" type="button" @click="backToList">← 返回案件列表</button>
        <span>案件详情</span>
      </div>
      <StatusState v-if="detail.loading" state="loading" title="正在加载案件详情…" />
      <StatusState
        v-else-if="detail.error"
        state="error"
        title="案件详情加载失败"
        :description="detail.error"
        @retry="openDetail(detail.id)"
      />
      <template v-else-if="detail.record">
        <section class="grc-detail-hero">
          <div>
            <h2>{{ detail.record.title }}</h2>
            <div class="grc-hero-meta">
              <span class="grc-num">{{ detail.record.caseNo }}</span>
              <span>{{ detail.record.typeLabel }}</span>
              <StatusBadge :label="detail.record.stageLabel" :tone="stageTone(detail.record.stage)" />
              <StatusBadge :label="detail.record.riskLabel" :tone="detail.record.risk === 'CRITICAL' || detail.record.risk === 'HIGH' ? 'danger' : 'warn'" />
              <span>{{ detail.record.roleLabel }}</span>
            </div>
          </div>
          <div class="grc-hero-amount">
            <span>争议标的</span>
            <strong>{{ currency(detail.record.amount) }}</strong>
          </div>
        </section>

        <div class="grc-detail-toolbar">
          <button
            class="grc-btn primary"
            type="button"
            :disabled="!advanceState.advance.visible || !advanceState.advance.allowed"
            :title="advanceState.advance.reason"
            @click="startAdvance"
          >
            推进至{{ advanceState.nextStageLabel || '下一阶段' }}
          </button>
          <span v-if="!advanceState.advance.allowed" class="grc-action-reason">{{ advanceState.advance.reason }}</span>
          <span class="grc-toolbar-note">最近更新 {{ dateText(detail.record.updatedAt) }}</span>
        </div>

        <div class="grc-detail-grid">
          <section class="grc-card">
            <header class="grc-card-head"><h3>案件要素</h3></header>
            <div class="grc-card-body">
              <div class="grc-kv">
                <div class="grc-kv-item"><span class="grc-kv-label">案号</span><span class="grc-kv-value grc-num">{{ detail.record.caseNo }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">法院 / 仲裁机构</span><span class="grc-kv-value">{{ detail.record.court || '—' }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">法院案号</span><span class="grc-kv-value">{{ detail.record.courtCaseNo || '—' }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">对方当事人</span><span class="grc-kv-value">{{ detail.record.counterparty || '—' }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">案件负责人</span><span class="grc-kv-value">{{ detail.record.owner || '—' }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">承办律师</span><span class="grc-kv-value">{{ detail.record.lawyerName || '—' }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">立案日期</span><span class="grc-kv-value">{{ dateText(detail.record.filedDate) }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">下次开庭</span><span class="grc-kv-value">{{ dateText(detail.record.nextHearingDate) }}</span></div>
                <div class="grc-kv-item"><span class="grc-kv-label">案件阶段</span><span class="grc-kv-value">{{ detail.record.stageLabel }}</span></div>
              </div>
              <p class="grc-template-desc" style="margin-top: 12px;">{{ detail.record.summary || '暂无案件摘要' }}</p>
            </div>
          </section>

          <section class="grc-card">
            <header class="grc-card-head"><h3>证据材料</h3><span class="grc-head-note">{{ detail.record.evidence.length }} 份</span></header>
            <div class="grc-card-body">
              <StatusState v-if="!detail.record.evidence.length" state="empty" title="暂无证据材料" description="可在证据准备阶段补充并登记材料。" />
              <div v-else class="grc-attach-list">
                <div v-for="file in detail.record.evidence" :key="file.id" class="grc-attach">
                  <span class="grc-attach-icon">{{ file.type }}</span>
                  <span class="grc-attach-name">{{ file.name }}</span>
                  <span class="grc-attach-size">{{ dateText(file.submittedAt) }}</span>
                </div>
              </div>
            </div>
          </section>
        </div>

        <section class="grc-card">
          <header class="grc-card-head"><h3>案件时间线</h3><span class="grc-head-note">阶段推进与关键节点</span></header>
          <div class="grc-card-body">
            <StatusState v-if="!detail.record.timeline.length" state="empty" title="暂无案件动态" />
            <div v-else class="grc-timeline">
              <div v-for="item in detail.record.timeline" :key="item.id" class="grc-timeline-item">
                <div class="grc-timeline-title">
                  <span>{{ item.title }}</span>
                  <time>{{ timelineTime(item.at) }}</time>
                </div>
                <p class="grc-timeline-detail">{{ item.operator }} · {{ item.detail }}</p>
              </div>
            </div>
          </div>
        </section>
      </template>
    </template>

    <template v-else>
      <section class="grc-toolbar">
        <div class="grc-inline-filters">
          <label class="grc-field grc-search">
            <span class="grc-field-label">关键词</span>
            <input v-model="filters.keyword" class="grc-input" type="search" placeholder="案号、案件名称、当事人或法院" aria-label="案件关键词" />
          </label>
          <label class="grc-field">
            <span class="grc-field-label">案件阶段</span>
            <select v-model="filters.stage" class="grc-select" aria-label="案件阶段">
              <option value="ALL">全部阶段</option>
              <option v-for="stage in LEGAL_CASE_STAGES" :key="stage.value" :value="stage.value">{{ stage.label }}</option>
            </select>
          </label>
          <label class="grc-field">
            <span class="grc-field-label">案件类型</span>
            <select v-model="filters.type" class="grc-select" aria-label="案件类型">
              <option value="ALL">全部类型</option>
              <option v-for="type in LEGAL_CASE_TYPES" :key="type.value" :value="type.value">{{ type.label }}</option>
            </select>
          </label>
          <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 件案件</span>
        </div>
      </section>

      <StatusState v-if="list.loading" state="loading" title="正在加载案件台账…" />
      <StatusState v-else-if="list.error" state="error" title="案件台账加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!filtered.length"
        state="empty"
        title="没有匹配的案件"
        description="调整关键词、阶段或类型筛选后重试。"
      />
      <div v-else class="grc-table-wrap">
        <table class="grc-table is-wide" aria-label="案件列表">
          <thead>
            <tr>
              <th>案件</th>
              <th style="width: 92px;">类型</th>
              <th>对方当事人 / 法院</th>
              <th class="grc-cell-amount" style="width: 116px;">标的额</th>
              <th style="width: 96px;">阶段</th>
              <th style="width: 84px;">负责人</th>
              <th style="width: 108px;">下次开庭</th>
              <th style="width: 82px;">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in filtered" :key="item.id" class="is-clickable" @click="openDetail(item.id)">
              <td>
                <div class="grc-cell-main">
                  <strong>{{ item.title }}</strong>
                  <span class="grc-cell-sub grc-num">{{ item.caseNo }} · {{ item.roleLabel }}</span>
                </div>
              </td>
              <td>{{ item.typeLabel }}</td>
              <td>
                <div class="grc-cell-main">
                  <span>{{ item.counterparty }}</span>
                  <span class="grc-cell-sub">{{ item.court }}</span>
                </div>
              </td>
              <td class="grc-cell-amount grc-num">{{ compactCurrency(item.amount) }}</td>
              <td><StatusBadge :label="item.stageLabel" :tone="stageTone(item.stage)" /></td>
              <td>{{ item.owner }}</td>
              <td>{{ item.nextHearingDate ? dateText(item.nextHearingDate) : '—' }}</td>
              <td class="grc-actions-cell">
                <button class="grc-btn small" type="button" @click.stop="openDetail(item.id)">详情</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>

    <RecordDialog
      v-if="advancing && detail.record"
      title="推进案件阶段"
      :description="`当前「${detail.record.stageLabel}」，推进后进入「${advanceState.nextStageLabel}」。`"
      :fields="[{ key: 'comment', label: '推进说明', type: 'textarea', required: true, placeholder: '记录开庭、证据交换、判决或执行等关键信息' }]"
      :summary="[
        { label: '案件', value: detail.record.caseNo },
        { label: '当前阶段', value: detail.record.stageLabel },
        { label: '目标阶段', value: advanceState.nextStageLabel }
      ]"
      submit-text="确认推进"
      :submit-handler="submitAdvance"
      @close="advancing = false"
      @submitted="advancing = false"
    />
  </div>
</template>
