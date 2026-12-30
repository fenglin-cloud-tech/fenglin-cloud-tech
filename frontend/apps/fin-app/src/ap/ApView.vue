<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { AP_PERMISSIONS, AP_SECTIONS } from './constants'
import ApDashboard from './ApDashboard.vue'
import SupplierList from './SupplierList.vue'
import InvoiceList from './InvoiceList.vue'
import PaymentList from './PaymentList.vue'
import AgingView from './AgingView.vue'
import PrepaymentView from './PrepaymentView.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(AP_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(AP_PERMISSIONS.WRITE))
const canRegister = computed(() => can.value.has(AP_PERMISSIONS.REGISTER))
const canPayment = computed(() => can.value.has(AP_PERMISSIONS.PAYMENT))

const sections = AP_SECTIONS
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
      <h3>无应付与结算访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ AP_PERMISSIONS.READ }}</code> 权限，无法查看供应商、采购发票与付款。
        请联系租户管理员在角色中授予「查看应付与结算」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>应付与结算</h3>
          <p class="fin-muted">
            供应商主数据、采购发票登记、付款核销、账龄分析与预付款共用同一租户与登录态。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可维护供应商与发票' : '只读（缺少 fin:ap:write）' }}
          </span>
          <span class="fin-badge" :class="canRegister ? 'tone-ok' : 'tone-warn'">
            {{ canRegister ? '可登记发票' : '不可登记（缺少 fin:ap:register）' }}
          </span>
          <span class="fin-badge" :class="canPayment ? 'tone-ok' : 'tone-warn'">
            {{ canPayment ? '可付款核销' : '不可付款（缺少 fin:ap:payment）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="应付与结算导航">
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

      <ApDashboard v-if="active === 'dashboard'" :key="`ap-dash-${reloadKey}`" :client="client" />
      <SupplierList
        v-else-if="active === 'suppliers'"
        :key="`ap-sup-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <InvoiceList
        v-else-if="active === 'invoices'"
        :key="`ap-inv-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-register="canRegister"
        :can-payment="canPayment"
        @changed="onChanged"
      />
      <PaymentList
        v-else-if="active === 'payments'"
        :key="`ap-pay-${reloadKey}`"
        :client="client"
        :can-payment="canPayment"
        @changed="onChanged"
      />
      <AgingView v-else-if="active === 'aging'" :key="`ap-aging-${reloadKey}`" :client="client" />
      <PrepaymentView
        v-else-if="active === 'prepayments'"
        :key="`ap-pre-${reloadKey}`"
        :client="client"
        :can-payment="canPayment"
        @changed="onChanged"
      />

      <p v-if="!canWrite" class="fin-perm-hint">
        新建供应商与采购发票已禁用：缺少 <code>fin:ap:write</code> 权限。
      </p>
      <p v-if="!canRegister" class="fin-perm-hint">
        采购发票「登记入账」已禁用：缺少 <code>fin:ap:register</code> 权限。
      </p>
      <p v-if="!canPayment" class="fin-perm-hint">
        付款单、预付款与核销已禁用：缺少 <code>fin:ap:payment</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
