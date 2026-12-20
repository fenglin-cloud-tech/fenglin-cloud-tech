<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import {
  ADMIN_ASSIGNEES,
  TICKET_PRIORITIES,
  TICKET_PRIORITY_MAP,
  TICKET_STATUSES,
  TICKET_STATUS_MAP
} from '../../constants'

const props = defineProps({
  catalog: { type: Array, default: () => [] },
  tickets: { type: Array, default: () => [] },
  filters: { type: Object, default: () => ({ status: 'ALL', keyword: '' }) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canApply: { type: Boolean, default: false },
  canHandle: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'retry', 'create', 'assign', 'resolve'])

const keyword = ref(props.filters.keyword || '')
const createOpen = ref(false)
const assignTarget = ref(null)
const resolveTarget = ref(null)
const formError = ref('')

const createForm = reactive({ catalogId: '', title: '', description: '', priority: 'MEDIUM' })
const assignForm = reactive({ assignee: ADMIN_ASSIGNEES[0], note: '' })
const resolveForm = reactive({ solution: '' })

watch(() => props.filters, value => {
  keyword.value = value.keyword || ''
}, { deep: true })

const stats = computed(() => ({
  open: props.tickets.filter(item => item.status === 'OPEN').length,
  assigned: props.tickets.filter(item => item.status === 'ASSIGNED').length,
  resolved: props.tickets.filter(item => item.status === 'RESOLVED').length,
  catalog: props.catalog.length
}))

function statusOf(item) {
  return TICKET_STATUS_MAP[item.status] || TICKET_STATUS_MAP.OPEN
}

function priorityOf(item) {
  return TICKET_PRIORITY_MAP[item.priority] || TICKET_PRIORITY_MAP.MEDIUM
}

function submitSearch() {
  emit('search', { ...props.filters, keyword: keyword.value.trim() })
}

function changeStatus(event) {
  emit('search', { ...props.filters, status: event.target.value })
}

function openCreate(item = null) {
  Object.assign(createForm, {
    catalogId: item?.id || props.catalog[0]?.id || '',
    title: item ? `${item.name}申请` : '',
    description: '',
    priority: 'MEDIUM'
  })
  formError.value = ''
  createOpen.value = true
}

function submitCreate() {
  if (!createForm.catalogId) {
    formError.value = '请选择服务目录'
    return
  }
  if (!createForm.title.trim()) {
    formError.value = '请填写工单标题'
    return
  }
  if (!createForm.description.trim()) {
    formError.value = '请填写需求描述'
    return
  }
  formError.value = ''
  emit('create', {
    catalogId: createForm.catalogId,
    title: createForm.title.trim(),
    description: createForm.description.trim(),
    priority: createForm.priority
  })
  createOpen.value = false
}

function openAssign(item) {
  assignTarget.value = item
  assignForm.assignee = ADMIN_ASSIGNEES[0]
  assignForm.note = ''
  formError.value = ''
}

function submitAssign() {
  if (!assignForm.assignee) {
    formError.value = '请选择处理人'
    return
  }
  formError.value = ''
  emit('assign', {
    id: assignTarget.value.id,
    assignee: assignForm.assignee,
    note: assignForm.note.trim()
  })
  assignTarget.value = null
}

function openResolve(item) {
  resolveTarget.value = item
  resolveForm.solution = ''
  formError.value = ''
}

function submitResolve() {
  if (!resolveForm.solution.trim()) {
    formError.value = '请填写处理结果'
    return
  }
  formError.value = ''
  emit('resolve', {
    id: resolveTarget.value.id,
    solution: resolveForm.solution.trim()
  })
  resolveTarget.value = null
}
</script>

<template>
  <section class="oac-card oac-admin-panel" aria-label="行政服务台">
    <header class="oac-admin-toolbar">
      <div class="oac-filters">
        <label class="oac-field">
          <span class="oac-field-label">工单状态</span>
          <select class="oac-select" :value="filters.status" aria-label="工单状态筛选" @change="changeStatus">
            <option v-for="item in TICKET_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="oac-field">
          <span class="oac-field-label">检索</span>
          <input
            v-model="keyword"
            class="oac-input"
            type="search"
            placeholder="工单号、标题、服务目录或申请人"
            aria-label="检索行政工单"
            @keyup.enter="submitSearch"
          />
        </label>
        <button class="oac-btn" type="button" @click="submitSearch">查询</button>
      </div>
      <div class="oac-toolbar-right">
        <button v-if="canApply" class="oac-btn primary" type="button" @click="openCreate()">提交工单</button>
        <span v-else class="oac-readonly-chip" title="缺少 oac:admin:write 权限">仅可查看，缺少 oac:admin:write</span>
      </div>
    </header>

    <div class="oac-admin-stats">
      <div class="oac-admin-stat is-warn">
        <span>待受理</span>
        <strong class="oac-num">{{ stats.open }}</strong>
      </div>
      <div class="oac-admin-stat is-info">
        <span>处理中</span>
        <strong class="oac-num">{{ stats.assigned }}</strong>
      </div>
      <div class="oac-admin-stat is-ok">
        <span>已完成</span>
        <strong class="oac-num">{{ stats.resolved }}</strong>
      </div>
      <div class="oac-admin-stat">
        <span>服务目录</span>
        <strong class="oac-num">{{ stats.catalog }}</strong>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载服务目录与工单…" compact />
    <StatusState
      v-else-if="error"
      state="error"
      title="行政服务台加载失败"
      :description="error"
      compact
      @retry="emit('retry')"
    />
    <template v-else>
      <section class="oac-admin-subpanel" aria-label="服务目录">
        <header class="oac-admin-subhead">
          <div>
            <span class="oac-kicker">SERVICE CATALOG</span>
            <h3>服务目录</h3>
          </div>
          <span class="oac-muted">{{ catalog.length }} 项服务</span>
        </header>
        <div v-if="catalog.length" class="oac-catalog-grid">
          <article v-for="item in catalog" :key="item.id" class="oac-catalog-card">
            <span class="oac-catalog-icon" aria-hidden="true">{{ item.icon }}</span>
            <div class="oac-catalog-body">
              <div class="oac-catalog-head">
                <strong>{{ item.name }}</strong>
                <span class="oac-chip oac-num">{{ item.code }}</span>
              </div>
              <p class="oac-muted">{{ item.description }}</p>
              <div class="oac-catalog-meta">
                <span>SLA {{ item.sla }}</span>
                <span>负责人 {{ item.owner }}</span>
              </div>
            </div>
            <button
              class="oac-btn small ghost"
              type="button"
              :disabled="!canApply || actionLoading"
              :title="canApply ? '提交工单' : '缺少 oac:admin:write 权限'"
              @click="openCreate(item)"
            >
              申请
            </button>
          </article>
        </div>
        <StatusState v-else state="empty" title="暂无服务目录" description="请联系行政管理员维护服务目录。" compact />
      </section>

      <section class="oac-admin-subpanel" aria-label="服务工单">
        <header class="oac-admin-subhead">
          <div>
            <span class="oac-kicker">SERVICE TICKETS</span>
            <h3>服务工单</h3>
          </div>
          <span class="oac-muted">{{ tickets.length }} 条</span>
        </header>
        <StatusState
          v-if="!tickets.length"
          state="empty"
          title="没有匹配的工单"
          description="调整状态或关键词筛选，或从服务目录提交新的工单。"
          compact
        />
        <div v-else class="oac-admin-table-wrap">
          <table class="oac-table oac-admin-table">
            <thead>
              <tr>
                <th>工单</th>
                <th>服务 / 标题</th>
                <th>优先级</th>
                <th>申请人</th>
                <th>处理人</th>
                <th>状态</th>
                <th class="is-actions">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in tickets" :key="item.id">
                <td><strong class="oac-num">{{ item.code }}</strong></td>
                <td>
                  <strong>{{ item.title }}</strong>
                  <div class="oac-muted">{{ item.catalogName }}</div>
                </td>
                <td><StatusBadge :label="priorityOf(item).label" :tone="priorityOf(item).tone" /></td>
                <td>
                  {{ item.requester }}
                  <div class="oac-muted">{{ item.department }}</div>
                </td>
                <td>{{ item.assignee || '待指派' }}</td>
                <td>
                  <StatusBadge :label="statusOf(item).label" :tone="statusOf(item).tone" />
                  <div v-if="item.solution" class="oac-muted oac-admin-solution">{{ item.solution }}</div>
                </td>
                <td class="is-actions">
                  <template v-if="!['RESOLVED', 'CLOSED'].includes(item.status)">
                    <button
                      class="oac-btn small ghost"
                      type="button"
                      :disabled="!canHandle || actionLoading"
                      :title="canHandle ? '指派处理人' : '缺少 oac:admin:approve 权限'"
                      @click="openAssign(item)"
                    >
                      指派
                    </button>
                    <button
                      v-if="item.status === 'ASSIGNED'"
                      class="oac-btn small primary"
                      type="button"
                      :disabled="!canHandle || actionLoading"
                      @click="openResolve(item)"
                    >
                      办结
                    </button>
                  </template>
                  <span v-else class="oac-muted">已办结</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <p v-if="!canHandle" class="oac-hint">
      当前账号缺少 <code>oac:admin:approve</code>，工单指派与办结按钮为禁用状态；提交工单需
      <code>oac:admin:write</code>。
    </p>
  </section>

  <div v-if="createOpen" class="oac-modal-backdrop" role="presentation" @click.self="createOpen = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="提交行政工单">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">SERVICE TICKET</span>
          <h2>提交行政工单</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="createOpen = false">×</button>
      </header>
      <div class="oac-modal-body">
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">服务目录 *</span>
            <select v-model="createForm.catalogId" class="oac-select" aria-label="服务目录">
              <option v-for="item in catalog" :key="item.id" :value="item.id">
                {{ item.name }} · SLA {{ item.sla }}
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">优先级</span>
            <select v-model="createForm.priority" class="oac-select" aria-label="工单优先级">
              <option v-for="item in TICKET_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">工单标题 *</span>
            <input v-model="createForm.title" class="oac-input" placeholder="如：12F 打印机频繁卡纸" aria-label="工单标题" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">需求描述 *</span>
            <textarea
              v-model="createForm.description"
              class="oac-textarea"
              rows="4"
              placeholder="说明位置、现象、期望完成时间与影响范围"
              aria-label="需求描述"
            ></textarea>
          </label>
        </div>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="createOpen = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitCreate">提交工单</button>
      </footer>
    </section>
  </div>

  <div v-if="assignTarget" class="oac-modal-backdrop" role="presentation" @click.self="assignTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="指派工单">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">ASSIGN TICKET</span>
          <h2>指派处理人</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="assignTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">{{ assignTarget.code }} · {{ assignTarget.title }}</p>
        <label class="oac-field full">
          <span class="oac-field-label">处理人</span>
          <select v-model="assignForm.assignee" class="oac-select" aria-label="处理人">
            <option v-for="name in ADMIN_ASSIGNEES" :key="name" :value="name">{{ name }}</option>
          </select>
        </label>
        <label class="oac-field full">
          <span class="oac-field-label">指派说明</span>
          <textarea v-model="assignForm.note" class="oac-textarea" rows="2" placeholder="到场时间、联系人等" aria-label="指派说明"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="assignTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitAssign">确认指派</button>
      </footer>
    </section>
  </div>

  <div v-if="resolveTarget" class="oac-modal-backdrop" role="presentation" @click.self="resolveTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="办结工单">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">RESOLVE TICKET</span>
          <h2>办结工单</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="resolveTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">{{ resolveTarget.code }} · {{ resolveTarget.title }}</p>
        <label class="oac-field full">
          <span class="oac-field-label">处理结果 *</span>
          <textarea
            v-model="resolveForm.solution"
            class="oac-textarea"
            rows="3"
            placeholder="说明处理动作、结果与后续注意事项"
            aria-label="处理结果"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="resolveTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitResolve">确认办结</button>
      </footer>
    </section>
  </div>
</template>
