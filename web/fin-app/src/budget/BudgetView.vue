<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { BUDGET_PERMISSIONS, BUDGET_SECTIONS } from './constants'
import BudgetDashboard from './BudgetDashboard.vue'
import BudgetModelList from './BudgetModelList.vue'
import BudgetPreparation from './BudgetPreparation.vue'
import BudgetVariance from './BudgetVariance.vue'
import BudgetChecks from './BudgetChecks.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  userName: { type: String, default: '' },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(BUDGET_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(BUDGET_PERMISSIONS.WRITE))
const canApprove = computed(() => can.value.has(BUDGET_PERMISSIONS.APPROVE))

const sections = BUDGET_SECTIONS
const active = ref(sections.some(item => item.key === props.initialSection) ? props.initialSection : 'dashboard')
const reloadKey = ref(0)
const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function refresh() {
  reloadKey.value += 1
}

function onChanged(message) {
  reloadKey.value += 1
  if (message) {
    showToast(message)
  }
}

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party">
    <div v-if="!canRead" class="fin-card fin-denied">
      <h3>无全面预算访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ BUDGET_PERMISSIONS.READ }}</code> 权限，无法查看预算模型、版本与执行数据。
        请联系租户管理员在角色中授予「查看全面预算」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>全面预算</h3>
          <p class="fin-muted">
            预算模型与版本、按维度编制、提交审批锁定、执行数（占用 / 实际）、差异分析与预算检查共用同一租户与登录态。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可编制与提交' : '只读（缺少 fin:budget:write）' }}
          </span>
          <span class="fin-badge" :class="canApprove ? 'tone-ok' : 'tone-warn'">
            {{ canApprove ? '可审批与锁定' : '不可审批（缺少 fin:budget:approve）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="全面预算导航">
        <button
          v-for="item in sections"
          :key="item.key"
          class="fin-subnav-item"
          :class="{ active: active === item.key }"
          type="button"
          @click="active = item.key"
        >
          {{ item.label }}
        </button>
      </nav>

      <BudgetDashboard
        v-if="active === 'dashboard'"
        :key="`bdg-dash-${reloadKey}`"
        :client="client"
        @changed="onChanged"
      />
      <BudgetModelList
        v-else-if="active === 'models'"
        :key="`bdg-models-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-approve="canApprove"
        :user-name="userName"
        @changed="onChanged"
      />
      <BudgetPreparation
        v-else-if="active === 'prepare'"
        :key="`bdg-prep-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :user-name="userName"
        @changed="onChanged"
      />
      <BudgetVariance
        v-else-if="active === 'variance'"
        :key="`bdg-var-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
      />
      <BudgetChecks
        v-else-if="active === 'checks'"
        :key="`bdg-chk-${reloadKey}`"
        :client="client"
      />

      <p v-if="!canWrite" class="fin-perm-hint">
        预算编制、保存与提交已禁用：缺少 <code>fin:budget:write</code> 权限。
      </p>
      <p v-if="!canApprove" class="fin-perm-hint">
        预算审批、驳回与锁定已禁用：缺少 <code>fin:budget:approve</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
