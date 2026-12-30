<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { COMPLIANCE_RULE_TYPES, COMPLIANCE_STATUSES, complianceStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canManage: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ status: 'ALL' })
const busyId = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function ruleTypeLabel(value) {
  return COMPLIANCE_RULE_TYPES.find(item => item.value === value)?.label || value
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingCompliance({ status: filters.status })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '合规完成率加载失败'
  } finally {
    data.loading = false
  }
}

async function remind(rule) {
  if (!props.canManage || busyId.value) {
    return
  }
  busyId.value = rule.id
  try {
    await props.client.remindTrainingCompliance(rule.id, {})
    flash(`已向「${rule.name}」未完成学员发送催办提醒`)
    emit('changed', '合规催办已发送')
    await load()
  } catch (e) {
    flash(e.message || '催办发送失败')
  } finally {
    busyId.value = ''
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-compliance">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>合规规则</span>
        <b>{{ data.summary.rules || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>覆盖员工</span>
        <b>{{ data.summary.employees || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已完成</span>
        <b>{{ data.summary.completed || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>逾期人数</span>
        <b>{{ data.summary.overdue || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>平均完成率</span>
        <b>{{ data.summary.avgRate || 0 }}%</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>完成状态</span>
          <select v-model="filters.status" aria-label="按合规状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in COMPLIANCE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small ghost" type="button" @click="filters.status = 'ALL'; load()">重置</button>
        <button class="hcm-btn small" type="button" @click="load">刷新</button>
      </div>
    </section>
    <p v-if="!canManage" class="hcm-perm-hint">合规催办已禁用：缺少 <code>hcm:training:publish</code> 权限。</p>

    <StatusState v-if="data.loading" state="loading" title="正在加载合规完成率…" />
    <StatusState v-else-if="data.error" state="error" title="合规完成率加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无合规规则" description="配置年度必修与岗位必修规则后，按部门统计完成率并支持催办。" />

    <div v-else class="hcm-training-compliance-list">
      <article v-for="rule in data.items" :key="rule.id" class="hcm-card hcm-training-compliance-card">
        <header class="hcm-training-plan-head">
          <div>
            <p class="hcm-muted hcm-cell-sub">
              {{ ruleTypeLabel(rule.ruleType) }} · {{ rule.targetGroup }} · 截止 {{ rule.dueDate }}
            </p>
            <h4>{{ rule.name }}</h4>
          </div>
          <span class="hcm-badge" :class="`tone-${complianceStatusMeta(rule.status).tone}`">
            {{ complianceStatusMeta(rule.status).label }}
          </span>
        </header>

        <div class="hcm-training-compliance-summary">
          <div class="hcm-training-budget-head">
            <span class="hcm-muted">
              已完成 {{ rule.completedEmployees }}/{{ rule.totalEmployees }} 人 · 逾期 {{ rule.overdueEmployees }} 人 ·
              必修 {{ rule.requiredCourseCount }} 门 / {{ rule.requiredHours }} 学时
            </span>
            <b>{{ rule.completionRate }}%</b>
          </div>
          <div class="hcm-progress" role="progressbar" :aria-valuenow="rule.completionRate" aria-valuemin="0" aria-valuemax="100">
            <span :style="{ width: `${Math.min(100, rule.completionRate)}%` }"></span>
          </div>
        </div>

        <div class="hcm-training-dept-grid">
          <div v-for="dept in rule.departments" :key="dept.name" class="hcm-training-dept">
            <div class="hcm-training-dept-head">
              <span>{{ dept.name }}</span>
              <span class="hcm-muted">{{ dept.completed }}/{{ dept.total }} · {{ dept.rate }}%</span>
            </div>
            <div class="hcm-progress thin">
              <span :style="{ width: `${Math.min(100, dept.rate)}%` }"></span>
            </div>
          </div>
        </div>

        <footer class="hcm-training-plan-foot">
          <span class="hcm-muted">最近催办：{{ rule.lastRemindedAt || '未催办' }}</span>
          <button
            class="hcm-btn small"
            type="button"
            :disabled="!canManage || busyId === rule.id"
            :title="canManage ? '' : '缺少 hcm:training:publish 权限'"
            @click="remind(rule)"
          >
            催办未完成学员
          </button>
        </footer>
      </article>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
