<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import { PM_PERMISSIONS, WORK_TYPES, TIMESHEET_STATUSES } from '../../constants'
import { dateText, hours as hoursText, today, weekDays, weekLabel, weekStartOf } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  entries: { type: Array, default: () => [] },
  weekStart: { type: String, default: () => weekStartOf() },
  tasks: { type: Array, default: () => [] },
  projectId: { type: String, default: '' },
  projectName: { type: String, default: '' },
  userName: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['prev', 'next', 'current', 'retry', 'create', 'submit', 'decide'])

const dialog = reactive({ open: false, error: '' })
const form = reactive({
  taskId: '',
  date: today(),
  hours: 8,
  workType: 'NORMAL',
  note: ''
})

const days = computed(() => weekDays(props.weekStart))
const users = computed(() => [...new Set(props.entries.map(item => item.user).filter(Boolean))])
const totalHours = computed(() => props.entries.reduce((total, item) => total + Number(item.hours || 0), 0))
const submittedCount = computed(() => props.entries.filter(item => item.status === 'SUBMITTED').length)
const approvedHours = computed(() => props.entries
  .filter(item => item.status === 'APPROVED')
  .reduce((total, item) => total + Number(item.hours || 0), 0))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  PM_PERMISSIONS.TIMESHEET_WRITE,
  PM_PERMISSIONS.TIMESHEET_APPROVE
]))

const sortedEntries = computed(() => [...props.entries].sort((a, b) => {
  const left = `${a.date}${a.user}`
  const right = `${b.date}${b.user}`
  return right.localeCompare(left)
}))

function entriesOf(user, date) {
  return props.entries.filter(item => item.user === user && item.date === date)
}

function openForm() {
  form.taskId = props.tasks[0]?.id || ''
  form.date = days.value.some(item => item.date === today()) ? today() : props.weekStart
  form.hours = 8
  form.workType = 'NORMAL'
  form.note = ''
  dialog.error = ''
  dialog.open = true
}

function submitForm() {
  if (!form.taskId) {
    dialog.error = '请选择任务'
    return
  }
  emit('create', {
    projectId: props.projectId,
    taskId: form.taskId,
    date: form.date,
    hours: Number(form.hours || 0),
    workType: form.workType,
    note: form.note
  })
}

watch(() => props.submitting, (value, oldValue) => {
  if (oldValue && !value && dialog.open) {
    dialog.open = false
  }
})
</script>

<template>
  <section>
    <div class="pm-timesheet-head">
      <div class="pm-week-nav">
        <button class="pm-btn small" type="button" @click="emit('prev')">上一周</button>
        <strong>{{ weekLabel(weekStart) }}</strong>
        <button class="pm-btn small" type="button" @click="emit('current')">本周</button>
        <button class="pm-btn small" type="button" @click="emit('next')">下一周</button>
      </div>
      <button v-if="canWrite" class="pm-btn copper" type="button" @click="openForm">+ 填报工时</button>
      <span v-else class="pm-muted" style="font-size: 11px;">无工时填报权限 · 仅可查看</span>
    </div>

    <div class="pm-stat-grid cols-4">
      <div class="pm-stat">
        <span class="pm-stat-label">本周合计工时</span>
        <strong class="pm-stat-value">{{ hoursText(totalHours) }}</strong>
        <div class="pm-stat-foot"><span>{{ entries.length }} 条记录</span><span class="pm-muted">{{ projectName }}</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">待审批</span>
        <strong class="pm-stat-value">{{ submittedCount }}</strong>
        <div class="pm-stat-foot"><span>需项目经理审批</span><span class="pm-warn-text">待处理</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已审批工时</span>
        <strong class="pm-stat-value">{{ hoursText(approvedHours) }}</strong>
        <div class="pm-stat-foot"><span>计入人工成本</span><span class="pm-ok-text">已确认</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">填报成员</span>
        <strong class="pm-stat-value">{{ users.length }}</strong>
        <div class="pm-stat-foot"><span>当前项目</span><span class="pm-muted">{{ userName || '当前用户' }}</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="工时操作已按权限收起"
      description="当前角色可查看工时周视图，以下入口已隐藏或禁用："
    />

    <StatusState v-if="loading" state="loading" title="正在加载工时周视图…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="工时加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else>
      <div class="pm-card">
        <div class="pm-card-head">
          <h4>周视图</h4>
          <span class="pm-muted">按成员 × 日期汇总</span>
        </div>
        <div class="pm-table-wrap">
          <table class="pm-table pm-week-table">
            <thead>
              <tr>
                <th>成员</th>
                <th v-for="day in days" :key="day.date" class="is-center">
                  {{ day.label }}<span class="pm-cell-sub">{{ day.day }}</span>
                </th>
                <th class="is-right">合计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="user in users" :key="user">
                <td><span class="pm-cell-main">{{ user }}</span></td>
                <td v-for="day in days" :key="`${user}-${day.date}`" class="is-center">
                  <template v-if="entriesOf(user, day.date).length">
                    <span class="pm-week-hours">
                      {{ entriesOf(user, day.date).reduce((total, item) => total + Number(item.hours || 0), 0) }}h
                    </span>
                    <span class="pm-week-status">
                      <StatusBadge
                        v-for="item in entriesOf(user, day.date)"
                        :key="item.id"
                        kind="timesheet"
                        :value="item.status"
                      />
                    </span>
                  </template>
                  <span v-else class="pm-muted">—</span>
                </td>
                <td class="is-right">
                  <span class="pm-num">{{ hoursText(entries.reduce((total, item) => (item.user === user ? total + Number(item.hours || 0) : total), 0)) }}</span>
                </td>
              </tr>
              <tr v-if="!users.length">
                <td :colspan="days.length + 2" class="is-center pm-muted">本周暂无工时记录</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head">
          <h4>工时明细与审批</h4>
          <span class="pm-muted">{{ entries.length }} 条</span>
        </div>
        <div class="pm-table-wrap">
          <table class="pm-table">
            <thead>
              <tr>
                <th>日期</th>
                <th>成员</th>
                <th>任务</th>
                <th class="is-right">工时</th>
                <th>类型</th>
                <th>说明</th>
                <th>状态</th>
                <th class="is-right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="entry in sortedEntries" :key="entry.id">
                <td><span class="pm-cell-main">{{ dateText(entry.date) }}</span></td>
                <td>{{ entry.user }}</td>
                <td>
                  <span class="pm-cell-main">{{ entry.taskName || '—' }}</span>
                  <span class="pm-cell-sub">{{ entry.projectName }}</span>
                </td>
                <td class="is-right"><span class="pm-num">{{ hoursText(entry.hours) }}</span></td>
                <td>{{ WORK_TYPES.find(item => item.value === entry.workType)?.label || entry.workType }}</td>
                <td class="pm-cell-sub">{{ entry.note || '—' }}</td>
                <td>
                  <StatusBadge kind="timesheet" :value="entry.status" />
                  <span v-if="entry.approver" class="pm-cell-sub">{{ entry.approver }} 审批</span>
                </td>
                <td class="is-right">
                  <div class="pm-actions">
                    <button
                      v-if="canWrite && ['DRAFT', 'REJECTED'].includes(entry.status)"
                      class="pm-link-btn"
                      type="button"
                      @click="emit('submit', entry)"
                    >提交</button>
                    <button
                      v-if="canApprove && entry.status === 'SUBMITTED'"
                      class="pm-link-btn"
                      type="button"
                      @click="emit('decide', entry, 'APPROVE')"
                    >通过</button>
                    <button
                      v-if="canApprove && entry.status === 'SUBMITTED'"
                      class="pm-link-btn"
                      type="button"
                      @click="emit('decide', entry, 'REJECT')"
                    >驳回</button>
                    <span v-if="!canWrite && !canApprove" class="pm-muted">只读</span>
                  </div>
                </td>
              </tr>
              <tr v-if="!sortedEntries.length">
                <td colspan="8" class="is-center pm-muted">本周暂无工时记录，可切换周次查看历史。</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="pm-muted" style="padding: 0 16px 14px; font-size: 11.5px;">
          已审批工时进入人工成本归集，驳回工时需成员修改后重新提交。
        </p>
      </div>
    </template>

    <div v-if="dialog.open" class="pm-modal-mask" role="presentation" @click.self="dialog.open = false">
      <div class="pm-modal" role="dialog" aria-modal="true">
        <header class="pm-modal-head">
          <h2>填报工时</h2>
          <p class="pm-muted">{{ projectName }} · {{ weekLabel(weekStart) }}</p>
        </header>
        <div class="pm-modal-body">
          <div class="pm-form-grid">
            <label class="pm-field is-span-2">
              <span class="pm-field-label">任务</span>
              <select v-model="form.taskId" class="pm-select" aria-label="工时任务">
                <option v-for="task in tasks" :key="task.id" :value="task.id">{{ task.wbs }} {{ task.name }}</option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">日期</span>
              <input v-model="form.date" class="pm-input" type="date" aria-label="工时日期" />
            </label>
            <label class="pm-field">
              <span class="pm-field-label">工时（小时）</span>
              <input v-model.number="form.hours" class="pm-input" type="number" min="0.5" max="24" step="0.5" aria-label="工时" />
            </label>
            <label class="pm-field">
              <span class="pm-field-label">工时类型</span>
              <select v-model="form.workType" class="pm-select" aria-label="工时类型">
                <option v-for="item in WORK_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">工作说明</span>
              <textarea v-model="form.note" class="pm-textarea" rows="2" aria-label="工作说明"></textarea>
            </label>
          </div>
          <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
        </div>
        <footer class="pm-modal-foot">
          <button class="pm-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="pm-btn primary" type="button" :disabled="submitting" @click="submitForm">
            {{ submitting ? '保存中…' : '保存工时为草稿' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
