<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import { ISSUE_LEVELS, ISSUE_TYPES, PM_PERMISSIONS } from '../../constants'
import { dateText } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  issues: { type: Array, default: () => [] },
  owners: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'create', 'update'])

const filter = ref('ALL')
const dialog = reactive({ open: false, error: '' })
const form = reactive({
  type: 'ISSUE',
  title: '',
  level: 'MEDIUM',
  owner: '',
  dueDate: '',
  impact: '',
  action: ''
})

const rows = computed(() => (filter.value === 'ALL'
  ? props.issues
  : props.issues.filter(item => item.type === filter.value)))
const openCount = computed(() => props.issues.filter(item => ['OPEN', 'TRACKING'].includes(item.status)).length)
const highRisk = computed(() => props.issues.filter(item => item.level === 'HIGH' && ['OPEN', 'TRACKING'].includes(item.status)).length)
const resolvedCount = computed(() => props.issues.filter(item => ['RESOLVED', 'CLOSED'].includes(item.status)).length)
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.TASK_WRITE]))

function openForm(type) {
  form.type = type
  form.title = ''
  form.level = type === 'RISK' ? 'MEDIUM' : 'HIGH'
  form.owner = props.owners[0] || ''
  form.dueDate = ''
  form.impact = ''
  form.action = ''
  dialog.error = ''
  dialog.open = true
}

function submitForm() {
  if (!form.title.trim()) {
    dialog.error = '请填写标题'
    return
  }
  emit('create', { ...form, title: form.title.trim() })
  dialog.open = false
}
</script>

<template>
  <section>
    <div class="pm-stat-grid cols-4">
      <div class="pm-stat">
        <span class="pm-stat-label">未关闭问题与风险</span>
        <strong class="pm-stat-value">{{ openCount }}</strong>
        <div class="pm-stat-foot"><span>待处理 / 跟踪中</span><span class="pm-warn-text">需跟进</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">高等级事项</span>
        <strong class="pm-stat-value">{{ highRisk }}</strong>
        <div class="pm-stat-foot"><span>影响里程碑</span><span class="pm-danger-text">优先处理</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已解决 / 关闭</span>
        <strong class="pm-stat-value">{{ resolvedCount }}</strong>
        <div class="pm-stat-foot"><span>累计处理</span><span class="pm-ok-text">已闭环</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">当前项目</span>
        <strong class="pm-stat-value" style="font-size: 15px;">{{ project?.name || '—' }}</strong>
        <div class="pm-stat-foot"><span>{{ project?.manager }}</span><span class="pm-muted">问题与风险台账</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="问题与风险维护已按权限收起"
      description="当前角色可查看台账，以下操作已隐藏或禁用："
    />

    <div class="pm-toolbar">
      <div class="pm-actions">
        <button class="pm-btn small" :class="{ primary: filter === 'ALL' }" type="button" @click="filter = 'ALL'">全部</button>
        <button class="pm-btn small" :class="{ primary: filter === 'ISSUE' }" type="button" @click="filter = 'ISSUE'">问题</button>
        <button class="pm-btn small" :class="{ primary: filter === 'RISK' }" type="button" @click="filter = 'RISK'">风险</button>
      </div>
      <div v-if="canWrite" class="pm-actions">
        <button class="pm-btn small copper" type="button" @click="openForm('ISSUE')">+ 登记问题</button>
        <button class="pm-btn small" type="button" @click="openForm('RISK')">+ 登记风险</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载问题与风险…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="问题与风险加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!rows.length"
      state="empty"
      title="暂无问题与风险"
      description="项目执行过程中的问题与风险将在此登记与跟踪。"
    />
    <div v-else class="pm-table-wrap">
      <table class="pm-table">
        <thead>
          <tr>
            <th>编号 / 标题</th>
            <th>类型</th>
            <th>等级</th>
            <th>状态</th>
            <th>负责人</th>
            <th>提出 / 期限</th>
            <th>影响与应对</th>
            <th class="is-right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in rows" :key="item.id">
            <td>
              <span class="pm-cell-main">{{ item.title }}</span>
              <span class="pm-cell-sub"><span class="pm-cell-no">{{ item.no }}</span></span>
            </td>
            <td><StatusBadge kind="issueType" :value="item.type" /></td>
            <td><StatusBadge kind="level" :value="item.level" /></td>
            <td><StatusBadge kind="issue" :value="item.status" /></td>
            <td>{{ item.owner || '—' }}</td>
            <td class="pm-cell-sub">{{ dateText(item.raisedAt) }}<br />至 {{ dateText(item.dueDate) }}</td>
            <td class="pm-cell-sub" style="max-width: 280px;">
              影响：{{ item.impact || '—' }}<br />
              应对：{{ item.action || '—' }}
            </td>
            <td class="is-right">
              <button
                v-if="canWrite && ['OPEN', 'TRACKING'].includes(item.status)"
                class="pm-link-btn"
                type="button"
                @click="emit('update', item, 'RESOLVED')"
              >标记解决</button>
              <span v-else class="pm-muted">—</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="dialog.open" class="pm-modal-mask" role="presentation" @click.self="dialog.open = false">
      <div class="pm-modal" role="dialog" aria-modal="true">
        <header class="pm-modal-head">
          <h2>{{ form.type === 'RISK' ? '登记风险' : '登记问题' }}</h2>
          <p class="pm-muted">{{ project?.name }}</p>
        </header>
        <div class="pm-modal-body">
          <div class="pm-form-grid">
            <label class="pm-field is-span-2">
              <span class="pm-field-label">标题 *</span>
              <input v-model="form.title" class="pm-input" aria-label="问题标题" />
            </label>
            <label class="pm-field">
              <span class="pm-field-label">类型</span>
              <select v-model="form.type" class="pm-select" aria-label="事项类型">
                <option v-for="item in ISSUE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">等级</span>
              <select v-model="form.level" class="pm-select" aria-label="事项等级">
                <option v-for="item in ISSUE_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">负责人</span>
              <select v-model="form.owner" class="pm-select" aria-label="事项负责人">
                <option v-for="item in owners" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">处理期限</span>
              <input v-model="form.dueDate" class="pm-input" type="date" aria-label="处理期限" />
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">影响说明</span>
              <textarea v-model="form.impact" class="pm-textarea" rows="2" aria-label="影响说明"></textarea>
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">应对措施</span>
              <textarea v-model="form.action" class="pm-textarea" rows="2" aria-label="应对措施"></textarea>
            </label>
          </div>
          <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
        </div>
        <footer class="pm-modal-foot">
          <button class="pm-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="pm-btn primary" type="button" :disabled="saving" @click="submitForm">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
