<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { TRAVEL_PERMISSIONS, TRAVEL_SECTIONS } from './constants'
import TravelDashboard from './TravelDashboard.vue'
import TravelRequests from './TravelRequests.vue'
import TravelStandards from './TravelStandards.vue'
import TravelBookings from './TravelBookings.vue'
import TravelReconciliation from './TravelReconciliation.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  userName: { type: String, default: '' },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(TRAVEL_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(TRAVEL_PERMISSIONS.WRITE))
const canApprove = computed(() => can.value.has(TRAVEL_PERMISSIONS.APPROVE))

const sections = TRAVEL_SECTIONS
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
      <h3>无商旅与差旅访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ TRAVEL_PERMISSIONS.READ }}</code> 权限，无法查看出差申请、差旅标准、预订与月度对账数据。
        请联系租户管理员在角色中授予「查看商旅与差旅」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>商旅与差旅</h3>
          <p class="fin-muted">
            出差申请与审批、职级差旅标准对照、机票 / 酒店 / 用车预订与改签取消、月度对账与回写报销，
            与费用报销共用同一租户、登录态与权限点。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可编制申请与变更预订' : '只读（缺少 fin:travel:write）' }}
          </span>
          <span class="fin-badge" :class="canApprove ? 'tone-ok' : 'tone-warn'">
            {{ canApprove ? '可审批出差申请' : '不可审批（缺少 fin:travel:approve）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="商旅与差旅导航">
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

      <TravelDashboard
        v-if="active === 'dashboard'"
        :key="`travel-dash-${reloadKey}`"
        :client="client"
        @go="active = $event"
      />
      <TravelRequests
        v-else-if="active === 'requests'"
        :key="`travel-req-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-approve="canApprove"
        :user-name="userName"
        @changed="onChanged"
      />
      <TravelStandards v-else-if="active === 'standards'" :key="`travel-std-${reloadKey}`" :client="client" />
      <TravelBookings
        v-else-if="active === 'bookings'"
        :key="`travel-bk-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <TravelReconciliation
        v-else-if="active === 'reconciliation'"
        :key="`travel-rc-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />

      <p v-if="!canWrite" class="fin-perm-hint">
        出差申请编制、预订改签取消与对账回写已禁用：缺少 <code>fin:travel:write</code> 权限。
      </p>
      <p v-if="!canApprove" class="fin-perm-hint">
        出差审批入口已隐藏：缺少 <code>fin:travel:approve</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
