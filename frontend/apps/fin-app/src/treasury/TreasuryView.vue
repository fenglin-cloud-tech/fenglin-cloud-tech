<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { TREASURY_PERMISSIONS, TREASURY_SECTIONS } from './constants'
import TreasuryDashboard from './TreasuryDashboard.vue'
import TreasuryAccounts from './TreasuryAccounts.vue'
import TreasuryPlans from './TreasuryPlans.vue'
import TreasuryInstructions from './TreasuryInstructions.vue'
import TreasuryPositions from './TreasuryPositions.vue'
import TreasuryBills from './TreasuryBills.vue'
import TreasurySweep from './TreasurySweep.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  userName: { type: String, default: '' },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(TREASURY_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(TREASURY_PERMISSIONS.WRITE))
const canExecute = computed(() => can.value.has(TREASURY_PERMISSIONS.EXECUTE))

const sections = TREASURY_SECTIONS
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
      <h3>无资金与银企访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ TREASURY_PERMISSIONS.READ }}</code> 权限，无法查看银行账户、资金计划、收付款指令、头寸、票据与归集数据。
        请联系租户管理员在角色中授予「查看资金与银企」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>资金与银企</h3>
          <p class="fin-muted">
            银行账户、资金计划、收付款指令与银企直连执行、头寸与余额、票据管理与资金归集，
            共用同一租户、登录态与权限点，指令执行受资金审批与账户状态约束。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可维护计划与指令' : '只读（缺少 fin:treasury:write）' }}
          </span>
          <span class="fin-badge" :class="canExecute ? 'tone-ok' : 'tone-warn'">
            {{ canExecute ? '可执行银企指令' : '不可执行（缺少 fin:treasury:execute）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="资金与银企导航">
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

      <TreasuryDashboard
        v-if="active === 'dashboard'"
        :key="`treasury-dash-${reloadKey}`"
        :client="client"
        @go="active = $event"
      />
      <TreasuryAccounts v-else-if="active === 'accounts'" :key="`treasury-acc-${reloadKey}`" :client="client" />
      <TreasuryPlans
        v-else-if="active === 'plans'"
        :key="`treasury-plan-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <TreasuryInstructions
        v-else-if="active === 'instructions'"
        :key="`treasury-inst-${reloadKey}`"
        :client="client"
        :permissions="permissions"
        :user-name="userName"
        @changed="onChanged"
      />
      <TreasuryPositions v-else-if="active === 'positions'" :key="`treasury-pos-${reloadKey}`" :client="client" />
      <TreasuryBills
        v-else-if="active === 'bills'"
        :key="`treasury-bill-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <TreasurySweep v-else-if="active === 'sweep'" :key="`treasury-sweep-${reloadKey}`" :client="client" />

      <p v-if="!canWrite" class="fin-perm-hint">
        资金计划提交、指令编制与票据背书已禁用：缺少 <code>fin:treasury:write</code> 权限。
      </p>
      <p v-if="!canExecute" class="fin-perm-hint">
        收付款指令执行已隐藏：缺少 <code>fin:treasury:execute</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
