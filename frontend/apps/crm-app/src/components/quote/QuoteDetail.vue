<script setup>
import { computed, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { currency, dateText, percent, timeText } from '../../format'

const props = defineProps({
  quote: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'submit-approval', 'approve', 'new-version', 'convert'])

const comment = ref('')

function approve(decision) {
  emit('approve', { decision, comment: comment.value })
  comment.value = ''
}

const approvalTone = computed(() => {
  const decision = props.quote?.approval?.decision
  if (decision === 'APPROVED') {
    return 'ok'
  }
  if (decision === 'REJECTED') {
    return 'danger'
  }
  return 'warn'
})
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载报价详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="quote">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ quote.no }}
            <StatusBadge kind="quote" :value="quote.status" />
            <span class="crm-badge copper">V{{ quote.version }}</span>
          </div>
          <span class="crm-cell-no">{{ quote.accountName }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="margin-bottom: 14px;">
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">含税总额</span>
              <strong class="crm-stat-value is-currency">{{ currency(quote.amount) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">未税金额</span>
              <strong class="crm-stat-value is-currency">{{ currency(quote.net) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">税额</span>
              <strong class="crm-stat-value is-currency">{{ currency(quote.taxAmount) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">整体折扣</span>
              <strong class="crm-stat-value">{{ percent(quote.discountRate, 1) }}</strong>
            </div>
          </div>
          <dl class="crm-facts">
            <div class="crm-fact"><dt>报价客户</dt><dd>{{ quote.accountName || '—' }}</dd></div>
            <div class="crm-fact"><dt>关联商机</dt><dd>{{ quote.opportunityName || '未关联' }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ quote.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>有效期至</dt><dd>{{ dateText(quote.validUntil) }}</dd></div>
            <div class="crm-fact"><dt>创建时间</dt><dd>{{ timeText(quote.createdAt) }}</dd></div>
            <div class="crm-fact"><dt>最近更新</dt><dd>{{ timeText(quote.updatedAt) }}</dd></div>
            <div v-if="quote.remark" class="crm-fact span-2"><dt>备注</dt><dd>{{ quote.remark }}</dd></div>
          </dl>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">报价明细 <em>{{ quote.lineCount }} 行</em></div>
          <span class="crm-muted" style="font-size: 11px;">税率 {{ percent(quote.taxRate, 0) }}</span>
        </div>
        <div class="crm-card-body">
          <table class="crm-lines">
            <thead>
              <tr>
                <th>项目名称</th>
                <th>规格</th>
                <th style="width: 50px;">单位</th>
                <th class="is-right" style="width: 64px;">数量</th>
                <th class="is-right" style="width: 110px;">单价</th>
                <th class="is-right" style="width: 70px;">折扣</th>
                <th class="is-right" style="width: 110px;">行金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in quote.lines" :key="line.id">
                <td>{{ line.itemName }}</td>
                <td class="crm-muted">{{ line.spec || '—' }}</td>
                <td>{{ line.unit }}</td>
                <td class="is-right crm-num">{{ line.quantity }}</td>
                <td class="is-right crm-num">{{ currency(line.unitPrice) }}</td>
                <td class="is-right crm-num">{{ percent(line.discountRate, 1) }}</td>
                <td class="is-right crm-num">
                  {{ currency(Number(line.quantity) * Number(line.unitPrice) * (1 - Number(line.discountRate || 0))) }}
                </td>
              </tr>
            </tbody>
          </table>
          <div class="crm-totals">
            <div class="crm-totals-row"><span>未折扣合计</span><span class="crm-num">{{ currency(quote.gross) }}</span></div>
            <div class="crm-totals-row"><span>未税金额</span><span class="crm-num">{{ currency(quote.net) }}</span></div>
            <div class="crm-totals-row"><span>税额</span><span class="crm-num">{{ currency(quote.taxAmount) }}</span></div>
            <div class="crm-totals-row is-total"><span>含税总额</span><span class="crm-num">{{ currency(quote.amount) }}</span></div>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">版本历史 <em>{{ quote.versionCount }} 个版本</em></div>
          <button
            v-if="actions.newVersion?.visible"
            class="crm-btn small"
            type="button"
            :disabled="!actions.newVersion.allowed"
            :title="actions.newVersion.reason"
            @click="emit('new-version')"
          >
            新建版本
          </button>
        </div>
        <div class="crm-card-body">
          <div class="crm-version-list">
            <div
              v-for="version in [...(quote.versions || [])].sort((a, b) => b.version - a.version)"
              :key="version.version"
              class="crm-version"
              :class="{ 'is-current': version.version === quote.version }"
            >
              <div>
                <strong>V{{ version.version }}</strong>
                <span v-if="version.version === quote.version" class="crm-badge copper" style="margin-left: 6px;">当前</span>
                <div class="crm-version-note">{{ version.note || '—' }} · {{ timeText(version.createdAt) }}</div>
              </div>
              <div style="text-align: right;">
                <div class="crm-num">{{ currency(version.amount) }}</div>
                <div class="crm-version-note">折扣 {{ percent(version.discountRate, 1) }} · {{ version.status }}</div>
              </div>
            </div>
            <span v-if="!quote.versions?.length" class="crm-muted" style="font-size: 11.5px;">暂无版本记录</span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">审批</div>
          <span class="crm-badge" :class="approvalTone">
            {{ quote.status === 'PENDING_APPROVAL' ? '待审批' : (quote.approval?.decision === 'APPROVED' ? '已通过' : quote.approval?.decision === 'REJECTED' ? '已驳回' : '未提交') }}
          </span>
        </div>
        <div class="crm-card-body">
          <div v-if="quote.approval?.decision" class="crm-sign-box" style="text-align: left;">
            <strong style="font-size: 13px;">审批人：{{ quote.approval.approver }}</strong>
            <p class="crm-muted" style="margin: 4px 0 0; font-size: 11.5px;">
              {{ timeText(quote.approval.at) }} · {{ quote.approval.decision === 'APPROVED' ? '通过' : '驳回' }}
            </p>
            <p v-if="quote.approval.comment" style="margin: 6px 0 0; font-size: 12px;">{{ quote.approval.comment }}</p>
          </div>

          <div v-if="quote.status === 'PENDING_APPROVAL' && actions.approve?.visible" style="margin-top: 12px;">
            <label class="crm-field">
              <span class="crm-field-label">审批意见</span>
              <textarea v-model="comment" class="crm-textarea" placeholder="通过或驳回理由将写入报价审计记录" aria-label="审批意见"></textarea>
            </label>
            <div class="crm-actions" style="justify-content: flex-start; margin-top: 10px;">
              <button class="crm-btn primary small" type="button" :disabled="!actions.approve.allowed" @click="approve('APPROVE')">
                审批通过
              </button>
              <button class="crm-btn danger small" type="button" :disabled="!actions.approve.allowed" @click="approve('REJECT')">
                驳回
              </button>
            </div>
          </div>
          <p v-if="quote.status === 'PENDING_APPROVAL' && !actions.approve?.visible" class="crm-muted" style="margin: 10px 0 0; font-size: 11.5px;">
            {{ actions.approve?.reason }}
          </p>

          <div class="crm-actions" style="justify-content: flex-start; margin-top: 14px;">
            <button
              v-if="actions.submit?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.submit.allowed"
              :title="actions.submit.reason"
              @click="emit('submit-approval')"
            >
              提交审批
            </button>
            <button
              v-if="actions.convert?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.convert.allowed"
              :title="actions.convert.reason"
              @click="emit('convert')"
            >
              转销售合同
            </button>
            <span v-if="quote.status === 'CONVERTED'" class="crm-ok-text" style="font-size: 11.5px;">
              已转销售合同，可前往「销售合同」页签查看签署进度。
            </span>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
