<script setup>
import { computed, reactive, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import { PM_PERMISSIONS } from '../../constants'
import { dateText, percent, compactCurrency, currency } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  baselines: { type: Array, default: () => [] },
  resources: { type: Array, default: () => [] },
  budget: { type: Object, default: () => ({}) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canBaseline: { type: Boolean, default: false },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false },
  saveError: { type: String, default: '' },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'create-baseline', 'approve-baseline', 'save-budget', 'save-resources'])

const budgetForm = reactive({ labor: 0, expense: 0, procurement: 0, contingency: 0 })
const resourceRows = reactive([])

watch(() => props.budget, value => {
  Object.assign(budgetForm, {
    labor: Number(value?.labor || 0),
    expense: Number(value?.expense || 0),
    procurement: Number(value?.procurement || 0),
    contingency: Number(value?.contingency || 0)
  })
}, { immediate: true, deep: true })

watch(() => props.resources, value => {
  resourceRows.splice(0, resourceRows.length, ...(value || []).map(item => ({ ...item })))
}, { immediate: true, deep: true })

const budgetTotal = computed(() => Number(budgetForm.labor || 0) + Number(budgetForm.expense || 0)
  + Number(budgetForm.procurement || 0) + Number(budgetForm.contingency || 0))
const resourceCost = computed(() => resourceRows.reduce((total, row) => total + Number(row.cost || 0), 0))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  PM_PERMISSIONS.PROJECT_BASELINE
]))
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载基线与资源预算…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="基线与资源预算加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else-if="project">
      <PermissionNote
        :notes="permissionNotes"
        title="基线冻结入口已按权限收起"
        description="当前角色可查看基线，以下操作已隐藏或禁用："
      />

      <div class="pm-card">
        <div class="pm-card-head">
          <div>
            <h4>项目基线</h4>
            <span class="pm-muted">冻结范围、进度与预算，作为变更对比基准</span>
          </div>
          <button
            v-if="canBaseline"
            class="pm-btn small copper"
            type="button"
            :disabled="saving"
            @click="emit('create-baseline')"
          >冻结新基线</button>
        </div>
        <div class="pm-table-wrap">
          <table class="pm-table">
            <thead>
              <tr>
                <th>版本 / 名称</th>
                <th>状态</th>
                <th>冻结时间</th>
                <th>计划周期</th>
                <th class="is-right">基线预算</th>
                <th>范围说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in baselines" :key="item.id">
                <td>
                  <span class="pm-cell-main">{{ item.version }} · {{ item.name }}</span>
                  <span class="pm-cell-sub">{{ item.createdBy }} 冻结 · 变更 {{ item.changeCount }} 次</span>
                </td>
                <td>
                  <StatusBadge :label="item.status === 'CURRENT' ? '当前基线' : '历史基线'" :tone="item.status === 'CURRENT' ? 'ok' : 'gray'" />
                  <button
                    v-if="canBaseline && item.rawStatus === 'DRAFT'"
                    class="pm-link-btn"
                    type="button"
                    :disabled="saving"
                    @click="emit('approve-baseline', item)"
                  >审批</button>
                </td>
                <td>{{ dateText(item.createdAt) }}</td>
                <td class="pm-cell-sub">{{ dateText(item.startDate) }} ~ {{ dateText(item.endDate) }}</td>
                <td class="is-right"><span class="pm-num">{{ currency(item.budget) }}</span></td>
                <td class="pm-cell-sub">{{ item.scope }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head">
          <div>
            <h4>项目预算</h4>
            <span class="pm-muted">总额 {{ compactCurrency(budgetTotal) }} · 资源计划成本 {{ compactCurrency(resourceCost) }}</span>
          </div>
          <button v-if="canWrite" class="pm-btn small primary" type="button" :disabled="saving" @click="emit('save-budget', { ...budgetForm })">
            保存预算
          </button>
        </div>
        <div class="pm-form-grid">
          <label class="pm-field">
            <span class="pm-field-label">人工预算（元）</span>
            <input v-model.number="budgetForm.labor" class="pm-input" type="number" min="0" :disabled="!canWrite" aria-label="人工预算" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">费用预算（元）</span>
            <input v-model.number="budgetForm.expense" class="pm-input" type="number" min="0" :disabled="!canWrite" aria-label="费用预算" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">采购预算（元）</span>
            <input v-model.number="budgetForm.procurement" class="pm-input" type="number" min="0" :disabled="!canWrite" aria-label="采购预算" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">预备费（元）</span>
            <input v-model.number="budgetForm.contingency" class="pm-input" type="number" min="0" :disabled="!canWrite" aria-label="预备费" />
          </label>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head">
          <div>
            <h4>资源计划</h4>
            <span class="pm-muted">角色投入与人工成本测算</span>
          </div>
          <button v-if="canWrite" class="pm-btn small" type="button" :disabled="saving" @click="emit('save-resources', resourceRows.map(row => ({ ...row })))">
            保存资源计划
          </button>
        </div>
        <div class="pm-table-wrap">
          <table class="pm-table">
            <thead>
              <tr>
                <th>成员</th>
                <th>项目角色</th>
                <th class="is-right">人数</th>
                <th class="is-right">投入比例</th>
                <th>计划周期</th>
                <th class="is-right">月单价（元）</th>
                <th class="is-right">人工成本（元）</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in resourceRows" :key="row.id">
                <td><span class="pm-cell-main">{{ row.name || '—' }}</span></td>
                <td>{{ row.role || '—' }}</td>
                <td class="is-right">{{ row.headcount }}</td>
                <td class="is-right"><span class="pm-num">{{ percent(row.allocation, 0) }}</span></td>
                <td class="pm-cell-sub">{{ dateText(row.startDate) }} ~ {{ dateText(row.endDate) }}</td>
                <td class="is-right"><span class="pm-num">{{ currency(row.monthlyRate) }}</span></td>
                <td class="is-right"><span class="pm-num">{{ currency(row.cost) }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-if="saveError" class="pm-error" style="padding: 10px 16px;">{{ saveError }}</p>
      </div>
    </template>
  </section>
</template>
