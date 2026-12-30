<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { TAX_PERMISSIONS, TAX_SECTIONS } from './constants'
import TaxDashboard from './TaxDashboard.vue'
import TaxRateList from './TaxRateList.vue'
import TaxInvoicePool from './TaxInvoicePool.vue'
import TaxVatSummary from './TaxVatSummary.vue'
import TaxSurtax from './TaxSurtax.vue'
import TaxCit from './TaxCit.vue'
import TaxPaymentList from './TaxPaymentList.vue'
import TaxLedger from './TaxLedger.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  initialSection: { type: String, default: '' }
})

const emit = defineEmits(['open-voucher'])

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(TAX_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(TAX_PERMISSIONS.WRITE))
const canFile = computed(() => can.value.has(TAX_PERMISSIONS.FILE))

const sections = TAX_SECTIONS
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

function openVoucher(entry) {
  emit('open-voucher', entry)
}

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party">
    <div v-if="!canRead" class="fin-card fin-denied">
      <h3>无税务与发票访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ TAX_PERMISSIONS.READ }}</code> 权限，无法查看税率税码、发票池、申报与税款缴纳数据。
        请联系租户管理员在角色中授予「查看税务与发票」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>税务与发票</h3>
          <p class="fin-muted">
            税率税码、销项 / 进项发票池、发票查验登记、增值税与附加税、企业所得税预缴、税款缴纳与税务台账共用同一租户与登录态。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可维护税码与缴税' : '只读（缺少 fin:tax:write）' }}
          </span>
          <span class="fin-badge" :class="canFile ? 'tone-ok' : 'tone-warn'">
            {{ canFile ? '可查验登记发票' : '不可查验（缺少 fin:tax:file）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="税务与发票导航">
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

      <TaxDashboard v-if="active === 'dashboard'" :key="`tax-dash-${reloadKey}`" :client="client" />
      <TaxRateList
        v-else-if="active === 'rates'"
        :key="`tax-rates-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <TaxInvoicePool
        v-else-if="active === 'invoices'"
        :key="`tax-inv-${reloadKey}`"
        :client="client"
        :can-file="canFile"
        @changed="onChanged"
      />
      <TaxVatSummary
        v-else-if="active === 'vat'"
        :key="`tax-vat-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-file="canFile"
      />
      <TaxSurtax v-else-if="active === 'surtax'" :key="`tax-sur-${reloadKey}`" :client="client" />
      <TaxCit v-else-if="active === 'cit'" :key="`tax-cit-${reloadKey}`" :client="client" />
      <TaxPaymentList
        v-else-if="active === 'payments'"
        :key="`tax-pay-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <TaxLedger
        v-else-if="active === 'ledger'"
        :key="`tax-led-${reloadKey}`"
        :client="client"
        @open-voucher="openVoucher"
      />

      <p v-if="!canWrite" class="fin-perm-hint">
        税率税码维护与税款缴纳已禁用：缺少 <code>fin:tax:write</code> 权限。
      </p>
      <p v-if="!canFile" class="fin-perm-hint">
        发票查验登记已禁用：缺少 <code>fin:tax:file</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
