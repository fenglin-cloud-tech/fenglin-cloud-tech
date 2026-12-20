<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { AR_PERMISSIONS, AR_SECTIONS } from './constants'
import ArDashboard from './ArDashboard.vue'
import CustomerList from './CustomerList.vue'
import InvoiceList from './InvoiceList.vue'
import ReceiptList from './ReceiptList.vue'
import AgingView from './AgingView.vue'
import CollectionView from './CollectionView.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(AR_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(AR_PERMISSIONS.WRITE))
const canIssue = computed(() => can.value.has(AR_PERMISSIONS.ISSUE))
const canReceipt = computed(() => can.value.has(AR_PERMISSIONS.RECEIPT))

const sections = AR_SECTIONS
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
      <h3>无应收与收入访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ AR_PERMISSIONS.READ }}</code> 权限，无法查看客户、销售发票与收款。
        请联系租户管理员在角色中授予「查看应收与收入」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>应收与收入</h3>
          <p class="fin-muted">
            客户主数据、销售发票、收款核销、账龄分析与催收提醒共用同一租户与登录态。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可维护客户与发票' : '只读（缺少 fin:ar:write）' }}
          </span>
          <span class="fin-badge" :class="canIssue ? 'tone-ok' : 'tone-warn'">
            {{ canIssue ? '可确认开票' : '不可开票（缺少 fin:ar:issue）' }}
          </span>
          <span class="fin-badge" :class="canReceipt ? 'tone-ok' : 'tone-warn'">
            {{ canReceipt ? '可收款核销' : '不可收款（缺少 fin:ar:receipt）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="应收与收入导航">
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

      <ArDashboard v-if="active === 'dashboard'" :key="`ar-dash-${reloadKey}`" :client="client" @changed="onChanged" />
      <CustomerList
        v-else-if="active === 'customers'"
        :key="`ar-cus-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <InvoiceList
        v-else-if="active === 'invoices'"
        :key="`ar-inv-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-issue="canIssue"
        :can-receipt="canReceipt"
        @changed="onChanged"
      />
      <ReceiptList
        v-else-if="active === 'receipts'"
        :key="`ar-rec-${reloadKey}`"
        :client="client"
        :can-receipt="canReceipt"
        @changed="onChanged"
      />
      <AgingView v-else-if="active === 'aging'" :key="`ar-aging-${reloadKey}`" :client="client" />
      <CollectionView
        v-else-if="active === 'collections'"
        :key="`ar-col-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />

      <p v-if="!canWrite" class="fin-perm-hint">
        新建客户、新建销售发票与编辑客户信息已禁用：缺少 <code>fin:ar:write</code> 权限。
      </p>
      <p v-if="!canIssue" class="fin-perm-hint">
        销售发票「确认开票」已禁用：缺少 <code>fin:ar:issue</code> 权限。
      </p>
      <p v-if="!canReceipt" class="fin-perm-hint">
        收款单登记与核销已禁用：缺少 <code>fin:ar:receipt</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
