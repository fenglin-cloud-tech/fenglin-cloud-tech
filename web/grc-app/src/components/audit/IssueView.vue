<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import {
  AUDIT_ISSUE_SEVERITIES,
  AUDIT_ISSUE_STATUSES,
  GRC_PERMISSIONS
} from '../../constants'
import { auditIssueActionState, missingPermissionNotes } from '../../permissions'
import { dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL', severity: 'ALL' })
const rectifying = ref(null)

// 后端契约：整改提交与验证需 grc:audit:execute
const writeNote = computed(() => missingPermissionNotes(props.permissionSet, [GRC_PERMISSIONS.AUDIT_EXECUTE]))

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (filters.severity !== 'ALL' && item.severity !== filters.severity) return false
    if (!keyword) return true
    return `${item.issueNo} ${item.title} ${item.department} ${item.owner} ${item.rectification}`
      .toLowerCase()
      .includes(keyword)
  })
})

const stats = computed(() => ({
  total: list.items.length,
  open: list.items.filter(item => ['OPEN', 'RECTIFYING'].includes(item.status)).length,
  overdue: list.items.filter(item => item.status === 'OVERDUE').length,
  verify: list.items.filter(item => item.status === 'PENDING_VERIFY').length,
  closed: list.items.filter(item => item.status === 'CLOSED').length
}))

function actionOf(issue) {
  return auditIssueActionState(issue, { permissionSet: props.permissionSet })
}

async function load() {
  list.loading = true
  list.error = ''
  try {
    const data = await client.auditIssues()
    list.items = data.items || []
  } catch (e) {
    list.error = e.message || '问题与整改跟踪加载失败'
  } finally {
    list.loading = false
  }
}

async function submitRectify(payload) {
  const issue = await client.rectifyAuditIssue(rectifying.value.id, {
    progress: Number(payload.progress),
    rectification: payload.rectification
  })
  rectifying.value = null
  showToast(`整改进度已更新为 ${issue.progress}%，状态：${issue.statusLabel}`)
  await load()
}

function statusTone(status) {
  return AUDIT_ISSUE_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

function severityTone(severity) {
  return AUDIT_ISSUE_SEVERITIES.find(item => item.value === severity)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="整改跟踪办理入口已禁用，问题台账仍可查看。" />

    <div class="grc-stat-grid five">
      <div class="grc-stat"><span class="grc-stat-label">问题总数</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>审计与自评发现</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">整改中</span><div class="grc-stat-value">{{ integer(stats.open) }}</div><div class="grc-stat-foot"><span>责任部门处理中</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已逾期</span><div class="grc-stat-value">{{ integer(stats.overdue) }}</div><div class="grc-stat-foot"><span class="grc-danger-text">需升级督办</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待验证</span><div class="grc-stat-value">{{ integer(stats.verify) }}</div><div class="grc-stat-foot"><span>审计复核整改证据</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已关闭</span><div class="grc-stat-value">{{ integer(stats.closed) }}</div><div class="grc-stat-foot"><span class="grc-ok-text">整改闭环</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="问题编号、描述、部门、责任人或整改措施" aria-label="审计问题关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">严重程度</span>
          <select v-model="filters.severity" class="grc-select" aria-label="审计问题严重程度">
            <option value="ALL">全部程度</option>
            <option v-for="item in AUDIT_ISSUE_SEVERITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">整改进度</span>
          <select v-model="filters.status" class="grc-select" aria-label="审计问题状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in AUDIT_ISSUE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 项</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载审计问题…" />
    <StatusState v-else-if="list.error" state="error" title="审计问题加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的审计问题" description="调整状态、严重程度或关键词筛选后重试。" />
    <div v-else class="grc-table-wrap">
      <table class="grc-table is-wider" aria-label="问题与整改跟踪">
        <thead>
          <tr>
            <th>审计问题</th>
            <th style="width: 84px;">来源</th>
            <th style="width: 66px;">程度</th>
            <th style="width: 118px;">责任部门</th>
            <th style="width: 68px;">责任人</th>
            <th style="width: 96px;">整改期限</th>
            <th style="width: 118px;">整改进度</th>
            <th style="width: 84px;">状态</th>
            <th style="width: 66px;">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <div class="grc-cell-main">
                <strong>{{ item.title }}</strong>
                <span class="grc-cell-sub">{{ item.issueNo }}<template v-if="item.linkedPlan"> · 关联 {{ item.linkedPlan }}</template></span>
                <span class="grc-cell-sub">整改措施：{{ item.rectification || '待补充' }} · 验证人 {{ item.verifier || '待指定' }}</span>
              </div>
            </td>
            <td>{{ item.sourceLabel }}</td>
            <td><StatusBadge :label="item.severityLabel" :tone="severityTone(item.severity)" /></td>
            <td>{{ item.department }}</td>
            <td>{{ item.owner }}</td>
            <td>{{ dateText(item.dueDate) }}</td>
            <td>
              <div class="grc-progress-bar"><span :style="`width: ${item.progress}%`"></span></div>
              <span class="grc-progress-text">{{ item.progress }}%</span>
            </td>
            <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
            <td class="grc-actions-cell">
              <button
                class="grc-btn small"
                type="button"
                :disabled="!actionOf(item).rectify.visible || !actionOf(item).rectify.allowed"
                :title="actionOf(item).rectify.reason"
                @click="rectifying = item"
              >
                更新整改
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <RecordDialog
      v-if="rectifying"
      title="更新整改跟踪"
      description="提交后状态按进度自动流转：未完成进入整改中，100% 进入待验证。"
      :fields="[
        { key: 'progress', label: '整改进度（%）', type: 'number', value: rectifying.progress, min: 0, max: 100 },
        { key: 'rectification', label: '整改措施与证据', type: 'textarea', value: rectifying.rectification, placeholder: '说明已完成动作、支撑证据与后续计划' }
      ]"
      :summary="[
        { label: '问题', value: rectifying.issueNo },
        { label: '责任部门', value: rectifying.department },
        { label: '整改期限', value: dateText(rectifying.dueDate) }
      ]"
      submit-text="保存整改"
      :submit-handler="submitRectify"
      @close="rectifying = null"
      @submitted="rectifying = null"
    />
  </div>
</template>
