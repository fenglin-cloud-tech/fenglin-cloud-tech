<script setup>
import { computed, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { PAYMENT_TERMS, metaOf } from '../../constants'
import { currency, dateText, timeText } from '../../format'

const props = defineProps({
  contract: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'submit', 'sign', 'close-contract'])

const clientSigner = ref('')

const termsLabel = computed(() => metaOf(PAYMENT_TERMS, props.contract?.paymentTerms).label)

function submitSign() {
  emit('sign', { clientSigner: clientSigner.value })
  clientSigner.value = ''
}
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载合同详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="contract">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ contract.name }}
            <StatusBadge kind="contract" :value="contract.status" />
          </div>
          <span class="crm-cell-no">{{ contract.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="margin-bottom: 14px;">
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">合同金额</span>
              <strong class="crm-stat-value is-currency">{{ currency(contract.amount) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">已开票</span>
              <strong class="crm-stat-value is-currency">{{ currency(contract.invoicedAmount) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">已回款</span>
              <strong class="crm-stat-value is-currency">{{ currency(contract.paidAmount) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">距到期</span>
              <strong class="crm-stat-value">{{ contract.daysToEnd }}<em class="crm-stat-unit">天</em></strong>
            </div>
          </div>
          <dl class="crm-facts">
            <div class="crm-fact"><dt>客户</dt><dd>{{ contract.accountName || '—' }}</dd></div>
            <div class="crm-fact"><dt>关联报价</dt><dd>{{ contract.quoteId || '—' }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ contract.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>付款条件</dt><dd>{{ termsLabel }}</dd></div>
            <div class="crm-fact"><dt>生效日期</dt><dd>{{ dateText(contract.startDate) }}</dd></div>
            <div class="crm-fact"><dt>到期日期</dt><dd>{{ dateText(contract.endDate) }}</dd></div>
            <div class="crm-fact"><dt>签署时间</dt><dd>{{ timeText(contract.signAt) }}</dd></div>
            <div class="crm-fact"><dt>我方签署人</dt><dd>{{ contract.signedBy || '—' }}</dd></div>
            <div class="crm-fact"><dt>客户签署人</dt><dd>{{ contract.clientSigner || '—' }}</dd></div>
            <div class="crm-fact"><dt>创建时间</dt><dd>{{ timeText(contract.createdAt) }}</dd></div>
            <div v-if="contract.remark" class="crm-fact span-2"><dt>备注</dt><dd>{{ contract.remark }}</dd></div>
          </dl>
        </div>
      </section>

      <section v-if="contract.status === 'PENDING_SIGN'" class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">电子签署</div>
          <span class="crm-badge warn">待签署</span>
        </div>
        <div class="crm-card-body">
          <div v-if="actions.sign?.visible">
            <div style="display: flex; align-items: flex-end; gap: 10px; flex-wrap: wrap;">
              <label class="crm-field" style="max-width: 260px;">
                <span class="crm-field-label">客户签署人</span>
                <input v-model="clientSigner" class="crm-input" placeholder="如：贺知远" aria-label="客户签署人" />
              </label>
              <button
                class="crm-btn copper"
                type="button"
                :disabled="!actions.sign.allowed"
                :title="actions.sign.reason"
                @click="submitSign"
              >
                确认签署
              </button>
            </div>
            <p class="crm-hint">签署后将记录我方签署人与时间，合同状态变为「已签署」并进入履约跟踪。</p>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">{{ actions.sign?.reason }}</p>
        </div>
      </section>

      <section v-if="contract.status === 'DRAFT'" class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">提交签署</div>
        </div>
        <div class="crm-card-body">
          <button
            v-if="actions.submit?.visible"
            class="crm-btn primary small"
            type="button"
            :disabled="!actions.submit.allowed"
            :title="actions.submit.reason"
            @click="emit('submit')"
          >
            提交签署流程
          </button>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">{{ actions.submit?.reason }}</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">发票与回款 <em>{{ contract.invoiceCount }} 张</em></div>
        </div>
        <div class="crm-card-body">
          <table v-if="contract.invoices?.length" class="crm-lines">
            <thead>
              <tr>
                <th>发票号</th>
                <th>状态</th>
                <th class="is-right">金额</th>
                <th class="is-right">已收</th>
                <th>开票日期</th>
                <th>应收日期</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in contract.invoices" :key="item.id">
                <td class="crm-cell-no">{{ item.no }}</td>
                <td><StatusBadge kind="invoice" :value="item.status" /></td>
                <td class="is-right crm-num">{{ currency(item.amount) }}</td>
                <td class="is-right crm-num">{{ currency(item.paidAmount) }}</td>
                <td>{{ dateText(item.issuedAt) }}</td>
                <td>{{ dateText(item.dueAt) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无发票记录，签署后由财务域开票并回写。</p>
        </div>
      </section>

      <div v-if="actions.close?.visible" class="crm-actions" style="justify-content: flex-start;">
        <button
          class="crm-btn small"
          type="button"
          :disabled="!actions.close.allowed"
          :title="actions.close.reason"
          @click="emit('close-contract')"
        >
          关闭合同
        </button>
        <span class="crm-muted" style="font-size: 11px;">关闭后不可再变更签署状态，仅保留归档查看。</span>
      </div>
    </template>
  </div>
</template>
