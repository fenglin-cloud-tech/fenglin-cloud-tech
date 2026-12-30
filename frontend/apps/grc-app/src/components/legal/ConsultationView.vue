<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import { CONSULTATION_PRIORITIES, CONSULTATION_STATUSES, GRC_PERMISSIONS } from '../../constants'
import { legalCreateState, missingPermissionNotes } from '../../permissions'
import { dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast, userName } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL', priority: 'ALL' })
const selectedId = ref('')
const creating = ref(false)

const createState = computed(() => legalCreateState({ permissionSet: props.permissionSet, label: '法律咨询工单' }))
const writeNote = computed(() => missingPermissionNotes(props.permissionSet, [GRC_PERMISSIONS.LEGAL_WRITE]))

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (filters.priority !== 'ALL' && item.priority !== filters.priority) return false
    if (!keyword) return true
    return `${item.ticketNo} ${item.title} ${item.department} ${item.requester} ${item.category}`
      .toLowerCase()
      .includes(keyword)
  })
})

const selected = computed(
  () => list.items.find(item => item.id === selectedId.value) || filtered.value[0] || null
)

const stats = computed(() => ({
  open: list.items.filter(item => item.status === 'OPEN').length,
  processing: list.items.filter(item => item.status === 'ASSIGNED').length,
  answered: list.items.filter(item => item.status === 'ANSWERED').length,
  closed: list.items.filter(item => item.status === 'CLOSED').length
}))

const departments = ['法务部', '智能制造事业部', '信息技术中心', '采购中心', '人力资源部', '渠道销售部']
const categories = ['合同审查', '数据合规', '劳动用工', '知识产权', '合规审查']

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.consultations()
  } catch (e) {
    list.error = e.message || '法律咨询工单加载失败'
  } finally {
    list.loading = false
  }
}

async function submitCreate(payload) {
  await client.createConsultation({ ...payload, requester: payload.requester || userName || '当前用户' })
  creating.value = false
  showToast('法律咨询工单已提交，法务将尽快受理')
  await load()
}

function statusTone(status) {
  return CONSULTATION_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="新建咨询工单入口已禁用，历史工单仍可查看。" />

    <div class="grc-stat-grid">
      <div class="grc-stat"><span class="grc-stat-label">待受理</span><div class="grc-stat-value">{{ integer(stats.open) }}</div><div class="grc-stat-foot"><span>超时未受理需升级</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">处理中</span><div class="grc-stat-value">{{ integer(stats.processing) }}</div><div class="grc-stat-foot"><span>法务答复中</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已答复</span><div class="grc-stat-value">{{ integer(stats.answered) }}</div><div class="grc-stat-foot"><span>业务可确认关闭</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已关闭</span><div class="grc-stat-value">{{ integer(stats.closed) }}</div><div class="grc-stat-foot"><span>纳入知识沉淀</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="工单号、标题、部门或申请人" aria-label="咨询工单关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">工单状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="咨询工单状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in CONSULTATION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">优先级</span>
          <select v-model="filters.priority" class="grc-select" aria-label="咨询优先级">
            <option value="ALL">全部优先级</option>
            <option v-for="item in CONSULTATION_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button
          class="grc-btn primary"
          type="button"
          :disabled="!createState.visible || !createState.allowed"
          :title="createState.reason"
          @click="creating = true"
        >
          新建咨询工单
        </button>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 单</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载法律咨询工单…" />
    <StatusState v-else-if="list.error" state="error" title="咨询工单加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的咨询工单" description="调整状态、优先级或关键词筛选后重试。" />
    <div v-else class="grc-party-layout">
      <section class="grc-card">
        <header class="grc-card-head"><h2>咨询工单</h2><span class="grc-head-note">受理 → 答复 → 关闭</span></header>
        <div class="grc-card-body" style="padding: 0;">
          <div style="overflow-x: auto;">
            <table class="grc-table is-wide" aria-label="法律咨询工单列表">
              <thead>
                <tr>
                  <th>工单</th>
                  <th style="width: 116px;">部门 / 申请人</th>
                  <th style="width: 86px;">分类</th>
                  <th style="width: 62px;">优先级</th>
                  <th style="width: 82px;">状态</th>
                  <th style="width: 76px;">法务</th>
                  <th style="width: 96px;">提交日期</th>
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
                      <span class="grc-cell-sub grc-num">{{ item.ticketNo }}</span>
                    </div>
                  </td>
                  <td>
                    <div class="grc-cell-main"><span>{{ item.department }}</span><span class="grc-cell-sub">{{ item.requester }}</span></div>
                  </td>
                  <td>{{ item.category }}</td>
                  <td><StatusBadge :label="item.priorityLabel" :tone="CONSULTATION_PRIORITIES.find(p => p.value === item.priority)?.tone || 'gray'" /></td>
                  <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
                  <td>{{ item.assignee || '—' }}</td>
                  <td>{{ dateText(item.createdAt) }}</td>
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
              <h3>{{ selected.title }}</h3>
              <span class="grc-party-code">{{ selected.ticketNo }} · {{ selected.category }}</span>
            </div>
            <StatusBadge :label="selected.statusLabel" :tone="statusTone(selected.status)" />
          </div>
          <div class="grc-party-contact">
            <div>提出部门：<strong>{{ selected.department }}</strong></div>
            <div>申请人：{{ selected.requester }}</div>
            <div>承办人：{{ selected.assignee || '待分配' }}</div>
            <div>提交日期：{{ dateText(selected.createdAt) }}</div>
            <div>期望答复：{{ dateText(selected.dueDate) }}</div>
          </div>
          <p class="grc-form-section-title" style="margin-top: 14px;">咨询问题</p>
          <div class="grc-question">{{ selected.question }}</div>
          <p class="grc-form-section-title" style="margin-top: 14px;">法务答复</p>
          <div v-if="selected.answer" class="grc-answer">{{ selected.answer }}</div>
          <div v-else class="grc-note">法务尚未答复，请关注工单状态与到期日。</div>
        </section>
      </aside>
    </div>

    <RecordDialog
      v-if="creating"
      title="新建法律咨询工单"
      description="提交后进入法务工单池，按优先级与到期日排期受理。"
      :fields="[
        { key: 'title', label: '咨询标题', required: true, wide: true, placeholder: '一句话概括需要法务判断的问题' },
        { key: 'department', label: '提出部门', type: 'select', options: departments.map(item => ({ value: item, label: item })) },
        { key: 'category', label: '咨询分类', type: 'select', options: categories.map(item => ({ value: item, label: item })) },
        { key: 'priority', label: '优先级', type: 'select', value: 'MEDIUM', options: CONSULTATION_PRIORITIES.map(item => ({ value: item.value, label: item.label })) },
        { key: 'dueDate', label: '期望答复日期', type: 'date' },
        { key: 'question', label: '问题描述', type: 'textarea', required: true, placeholder: '补充背景、条款原文与业务诉求' }
      ]"
      submit-text="提交工单"
      :submit-handler="submitCreate"
      @close="creating = false"
      @submitted="creating = false"
    />
  </div>
</template>
