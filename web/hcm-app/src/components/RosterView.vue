<script setup>
import { computed, reactive, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import { EMPLOYEE_STATUSES } from '../constants'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({ keyword: '', departmentId: '', status: 'ALL' }) },
  departments: { type: Array, default: () => [] },
  canWrite: { type: Boolean, default: false },
  scopeLabel: { type: String, default: '' },
  lockedDepartmentId: { type: String, default: '' }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'view', 'onboard'])

const draft = reactive({ keyword: '', departmentId: '', status: 'ALL' })

watch(
  () => props.filters,
  value => {
    draft.keyword = value.keyword || ''
    draft.departmentId = value.departmentId || ''
    draft.status = value.status || 'ALL'
  },
  { immediate: true, deep: true }
)

const pageCount = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.size))))

const pageItems = computed(() => {
  const count = pageCount.value
  if (count <= 5) {
    return Array.from({ length: count }, (_, index) => index + 1)
  }
  const start = Math.max(1, Math.min(props.page - 2, count - 4))
  return Array.from({ length: 5 }, (_, index) => start + index)
})

const rangeText = computed(() => {
  if (!props.total) {
    return '共 0 条'
  }
  const start = (props.page - 1) * props.size + 1
  const end = Math.min(props.total, props.page * props.size)
  return `第 ${start}-${end} 条 / 共 ${props.total} 条`
})

function submit() {
  emit('search', {
    keyword: draft.keyword.trim(),
    departmentId: draft.departmentId,
    status: draft.status
  })
}

function reset() {
  draft.keyword = ''
  draft.departmentId = props.lockedDepartmentId || ''
  draft.status = 'ALL'
  emit('reset')
}
</script>

<template>
  <section class="hcm-roster">
    <div v-if="scopeLabel" class="hcm-scope">{{ scopeLabel }}</div>

    <div class="hcm-card hcm-toolbar">
      <div class="hcm-filter-grid">
        <label class="hcm-field hcm-compact">
          <span>关键词</span>
          <input
            v-model="draft.keyword"
            type="search"
            placeholder="姓名 / 工号 / 手机号 / 岗位"
            aria-label="搜索员工"
            @keyup.enter="submit"
          />
        </label>
        <label class="hcm-field hcm-compact">
          <span>部门</span>
          <select v-model="draft.departmentId" aria-label="按部门筛选" :disabled="Boolean(lockedDepartmentId)">
            <option value="">全部部门</option>
            <option v-for="item in departments" :key="item.id" :value="item.id">
              {{ '　'.repeat(item.depth) }}{{ item.name }}
            </option>
          </select>
        </label>
        <label class="hcm-field hcm-compact">
          <span>状态</span>
          <select v-model="draft.status" aria-label="按状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in EMPLOYEE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="hcm-filter-actions">
          <button class="hcm-btn primary" type="button" @click="submit">查询</button>
          <button class="hcm-btn" type="button" @click="reset">重置</button>
        </div>
        <div class="hcm-toolbar-right">
          <button v-if="canWrite" class="hcm-btn primary" type="button" @click="emit('onboard')">
            入职办理
          </button>
        </div>
      </div>
    </div>

    <div class="hcm-card hcm-list-card">
      <div class="hcm-card-head">
        <h3>员工花名册</h3>
        <span class="hcm-muted">{{ rangeText }}</span>
      </div>

      <StatusState v-if="loading" state="loading" title="正在加载员工花名册…" />
      <StatusState
        v-else-if="error"
        state="error"
        title="花名册加载失败"
        :description="error"
        @retry="submit"
      />
      <StatusState
        v-else-if="!items.length"
        state="empty"
        title="没有符合条件的员工"
        description="调整关键词、部门或状态后重试。"
      >
        <template #action>
          <button class="hcm-btn" type="button" @click="reset">清空筛选</button>
        </template>
      </StatusState>

      <template v-else>
        <div class="hcm-table-wrap">
          <table class="hcm-table hcm-roster-table">
            <thead>
              <tr>
                <th>员工</th>
                <th>部门</th>
                <th>岗位</th>
                <th>状态</th>
                <th>入职日期</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="employee in items" :key="employee.id">
                <td data-label="员工">
                  <div class="hcm-person">
                    <span class="hcm-avatar">{{ employee.name.charAt(0) }}</span>
                    <div>
                      <div class="hcm-cell-main">{{ employee.name }}</div>
                      <div class="hcm-muted hcm-cell-sub">{{ employee.employeeNo }}</div>
                    </div>
                  </div>
                </td>
                <td data-label="部门">{{ employee.departmentName || '—' }}</td>
                <td data-label="岗位">{{ employee.positionName }}</td>
                <td data-label="状态"><StatusBadge :status="employee.status" /></td>
                <td data-label="入职日期">{{ employee.hireDate }}</td>
                <td data-label="操作" class="right">
                  <button class="hcm-btn small" type="button" @click="emit('view', employee.id)">查看</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="hcm-pagination">
          <span class="hcm-muted">{{ rangeText }}</span>
          <div class="hcm-page-buttons">
            <button
              class="hcm-btn small"
              type="button"
              :disabled="page <= 1"
              @click="emit('page-change', page - 1)"
            >
              上一页
            </button>
            <button
              v-for="item in pageItems"
              :key="item"
              class="hcm-btn small"
              :class="{ 'is-on': item === page }"
              type="button"
              @click="emit('page-change', item)"
            >
              {{ item }}
            </button>
            <button
              class="hcm-btn small"
              type="button"
              :disabled="page >= pageCount"
              @click="emit('page-change', page + 1)"
            >
              下一页
            </button>
          </div>
        </div>
      </template>
    </div>
  </section>
</template>
