<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { ACTIVITY_TYPES, INDUSTRIES, TIMELINE_TYPES, metaOf } from '../../constants'
import { compactCurrency, currency, dateText, percent, quantity, timeText } from '../../format'

const props = defineProps({
  account: { type: Object, default: null },
  aggregate: { type: Object, default: null },
  timeline: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits([
  'retry',
  'add-contact',
  'add-tag',
  'remove-tag',
  'add-activity',
  'open-opportunity',
  'open-quote',
  'open-contract'
])

const addingContact = ref(false)
const addingActivity = ref(false)
const tagInput = ref('')

const contactForm = reactive({ name: '', title: '', phone: '', email: '', primary: false })
const activityForm = reactive({ type: 'CALL', title: '', content: '' })

const industryLabel = computed(() => metaOf(INDUSTRIES, props.account?.industry).label)
const summary = computed(() => props.aggregate?.summary || {})

function submitContact() {
  if (!contactForm.name.trim()) {
    return
  }
  emit('add-contact', { ...contactForm })
  contactForm.name = ''
  contactForm.title = ''
  contactForm.phone = ''
  contactForm.email = ''
  contactForm.primary = false
  addingContact.value = false
}

function submitActivity() {
  if (!activityForm.title.trim()) {
    return
  }
  emit('add-activity', { ...activityForm })
  activityForm.title = ''
  activityForm.content = ''
  addingActivity.value = false
}

function addTag() {
  const value = tagInput.value.trim()
  if (!value) {
    return
  }
  emit('add-tag', value)
  tagInput.value = ''
}

function toneOf(type) {
  return metaOf(TIMELINE_TYPES, type).tone === 'gray' ? '' : metaOf(TIMELINE_TYPES, type).tone
}
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载客户 360…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="account">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ account.name }}
            <StatusBadge kind="level" :value="account.level" />
            <StatusBadge kind="account" :value="account.status" />
          </div>
          <span class="crm-cell-no">{{ account.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-health" style="margin-bottom: 14px;">
            <span class="crm-muted" style="font-size: 11px;">客户健康度</span>
            <div class="crm-health-bar"><span :style="`width: ${Math.min(100, account.healthScore || 0)}%`"></span></div>
            <strong class="crm-num">{{ account.healthScore }} / 100</strong>
          </div>
          <dl class="crm-facts">
            <div class="crm-fact"><dt>所属行业</dt><dd>{{ industryLabel }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ account.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>区域</dt><dd>{{ account.region || '—' }}</dd></div>
            <div class="crm-fact"><dt>客户来源</dt><dd>{{ account.source || '—' }}</dd></div>
            <div class="crm-fact"><dt>联系电话</dt><dd>{{ account.phone || '—' }}</dd></div>
            <div class="crm-fact"><dt>邮箱</dt><dd>{{ account.email || '—' }}</dd></div>
            <div class="crm-fact"><dt>官网</dt><dd>{{ account.website || '—' }}</dd></div>
            <div class="crm-fact"><dt>税号</dt><dd>{{ account.taxNo || '—' }}</dd></div>
            <div class="crm-fact"><dt>信用额度</dt><dd>{{ currency(account.creditLimit) }}</dd></div>
            <div class="crm-fact"><dt>年营业额</dt><dd>{{ compactCurrency(account.annualRevenue) }}</dd></div>
            <div class="crm-fact"><dt>员工规模</dt><dd>{{ quantity(account.employees) }} 人</dd></div>
            <div class="crm-fact"><dt>地址</dt><dd>{{ account.address || '—' }}</dd></div>
          </dl>
          <p v-if="account.remark" class="crm-muted" style="margin: 12px 0 0; font-size: 12px;">
            {{ account.remark }}
          </p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">360 聚合快照 <em>商机 / 报价 / 合同 / 发票</em></div>
          <span class="crm-cell-sub">最近活动 {{ dateText(summary.lastActivityAt) }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-360-grid">
            <div class="crm-360-card">
              <div class="crm-360-head">
                <strong>商机</strong>
                <span class="crm-badge copper">{{ summary.openOpportunityCount || 0 }} 个在谈</span>
              </div>
              <div class="crm-360-amount">{{ compactCurrency(summary.pipelineAmount) }}</div>
              <div class="crm-cell-sub" style="margin-bottom: 7px;">
                加权预测 {{ compactCurrency(summary.weightedAmount) }}
              </div>
              <div class="crm-mini-list">
                <button
                  v-for="item in aggregate.opportunities.slice(0, 3)"
                  :key="item.id"
                  class="crm-mini-row"
                  type="button"
                  style="border: 0; text-align: left; cursor: pointer;"
                  @click="emit('open-opportunity', item)"
                >
                  <span>{{ item.name }}</span>
                  <span class="crm-num">{{ currency(item.amount) }}</span>
                </button>
                <span v-if="!aggregate.opportunities.length" class="crm-muted" style="font-size: 11px;">暂无商机</span>
              </div>
            </div>

            <div class="crm-360-card">
              <div class="crm-360-head">
                <strong>报价</strong>
                <span class="crm-badge warn">{{ summary.quoteCount || 0 }} 份</span>
              </div>
              <div class="crm-360-amount">{{ compactCurrency(summary.quoteAmount) }}</div>
              <div class="crm-cell-sub" style="margin-bottom: 7px;">含税报价总额</div>
              <div class="crm-mini-list">
                <button
                  v-for="item in aggregate.quotes.slice(0, 3)"
                  :key="item.id"
                  class="crm-mini-row"
                  type="button"
                  style="border: 0; text-align: left; cursor: pointer;"
                  @click="emit('open-quote', item)"
                >
                  <span>{{ item.no }} · V{{ item.version }}</span>
                  <span class="crm-num">{{ currency(item.amount) }}</span>
                </button>
                <span v-if="!aggregate.quotes.length" class="crm-muted" style="font-size: 11px;">暂无报价</span>
              </div>
            </div>

            <div class="crm-360-card">
              <div class="crm-360-head">
                <strong>合同</strong>
                <span class="crm-badge ok">{{ summary.contractCount || 0 }} 份</span>
              </div>
              <div class="crm-360-amount">{{ compactCurrency(summary.contractAmount) }}</div>
              <div class="crm-cell-sub" style="margin-bottom: 7px;">签约合同总额</div>
              <div class="crm-mini-list">
                <button
                  v-for="item in aggregate.contracts.slice(0, 3)"
                  :key="item.id"
                  class="crm-mini-row"
                  type="button"
                  style="border: 0; text-align: left; cursor: pointer;"
                  @click="emit('open-contract', item)"
                >
                  <span>{{ item.name }}</span>
                  <span class="crm-num">{{ currency(item.amount) }}</span>
                </button>
                <span v-if="!aggregate.contracts.length" class="crm-muted" style="font-size: 11px;">暂无合同</span>
              </div>
            </div>

            <div class="crm-360-card">
              <div class="crm-360-head">
                <strong>发票与回款</strong>
                <span class="crm-badge" :class="summary.overdueCount ? 'danger' : 'info'">
                  逾期 {{ summary.overdueCount || 0 }}
                </span>
              </div>
              <div class="crm-360-amount">{{ compactCurrency(summary.invoicedAmount) }}</div>
              <div class="crm-cell-sub" style="margin-bottom: 7px;">
                未收 {{ currency(summary.unpaidAmount) }}
              </div>
              <div class="crm-mini-list">
                <div v-for="item in aggregate.invoices.slice(0, 3)" :key="item.id" class="crm-mini-row">
                  <span>{{ item.no }}</span>
                  <span class="crm-num">{{ currency(item.amount) }}</span>
                </div>
                <span v-if="!aggregate.invoices.length" class="crm-muted" style="font-size: 11px;">暂无发票</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">标签 <em>用于客户分层与筛选</em></div>
          <button
            v-if="canWrite"
            class="crm-btn small"
            type="button"
            @click="$refs.tagInput?.focus()"
          >
            添加标签
          </button>
        </div>
        <div class="crm-card-body">
          <div class="crm-tags" style="margin-bottom: 10px;">
            <span v-for="tag in account.tags" :key="tag" class="crm-tag">
              {{ tag }}
              <button
                v-if="canWrite"
                type="button"
                :aria-label="`移除标签 ${tag}`"
                @click="emit('remove-tag', tag)"
              >
                ×
              </button>
            </span>
            <span v-if="!account.tags?.length" class="crm-muted" style="font-size: 11.5px;">暂无标签</span>
          </div>
          <div v-if="canWrite" style="display: flex; gap: 8px;">
            <input
              ref="tagInput"
              v-model="tagInput"
              class="crm-input"
              placeholder="输入标签后回车，例如：战略客户"
              aria-label="新增标签"
              style="max-width: 280px;"
              @keyup.enter="addTag"
            />
            <button class="crm-btn small" type="button" @click="addTag">添加</button>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">联系人 <em>{{ account.contacts?.length || 0 }} 人</em></div>
          <button
            v-if="canWrite"
            class="crm-btn small"
            type="button"
            @click="addingContact = !addingContact"
          >
            {{ addingContact ? '取消' : '新增联系人' }}
          </button>
        </div>
        <div class="crm-card-body">
          <div v-if="addingContact" class="crm-card" style="padding: 12px; margin-bottom: 12px; box-shadow: none;">
            <div class="crm-form-grid">
              <label class="crm-field">
                <span class="crm-field-label">姓名 *</span>
                <input v-model="contactForm.name" class="crm-input" aria-label="联系人姓名" />
              </label>
              <label class="crm-field">
                <span class="crm-field-label">职位</span>
                <input v-model="contactForm.title" class="crm-input" aria-label="联系人职位" />
              </label>
              <label class="crm-field">
                <span class="crm-field-label">电话</span>
                <input v-model="contactForm.phone" class="crm-input" aria-label="联系人电话" />
              </label>
              <label class="crm-field">
                <span class="crm-field-label">邮箱</span>
                <input v-model="contactForm.email" class="crm-input" aria-label="联系人邮箱" />
              </label>
            </div>
            <label class="crm-check" style="margin-top: 10px;">
              <input v-model="contactForm.primary" type="checkbox" />
              设为首要联系人
            </label>
            <div style="margin-top: 10px;">
              <button class="crm-btn primary small" type="button" @click="submitContact">保存联系人</button>
            </div>
          </div>

          <div class="crm-contact-list">
            <div v-for="contact in account.contacts" :key="contact.id" class="crm-contact">
              <div style="display: flex; gap: 9px; min-width: 0;">
                <span class="crm-avatar" aria-hidden="true">{{ contact.name?.slice(0, 1) }}</span>
                <div>
                  <div class="crm-contact-name">
                    {{ contact.name }}
                    <span v-if="contact.primary" class="crm-badge copper">首要</span>
                  </div>
                  <div class="crm-contact-meta">
                    {{ contact.title || '—' }}<br />
                    {{ contact.phone || '—' }} · {{ contact.email || '—' }}
                  </div>
                </div>
              </div>
            </div>
            <span v-if="!account.contacts?.length" class="crm-muted" style="font-size: 11.5px;">
              暂无联系人，建议至少维护一名首要联系人。
            </span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">活动时间线 <em>{{ timeline.length }} 条</em></div>
          <button
            v-if="canWrite"
            class="crm-btn small"
            type="button"
            @click="addingActivity = !addingActivity"
          >
            {{ addingActivity ? '取消' : '记录活动' }}
          </button>
        </div>
        <div class="crm-card-body">
          <div v-if="addingActivity" class="crm-card" style="padding: 12px; margin-bottom: 14px; box-shadow: none;">
            <div class="crm-form-grid">
              <label class="crm-field">
                <span class="crm-field-label">活动类型</span>
                <select v-model="activityForm.type" class="crm-select" aria-label="活动类型">
                  <option v-for="item in ACTIVITY_TYPES" :key="item.value" :value="item.value">
                    {{ item.label }}
                  </option>
                </select>
              </label>
              <label class="crm-field">
                <span class="crm-field-label">主题 *</span>
                <input v-model="activityForm.title" class="crm-input" aria-label="活动主题" />
              </label>
              <label class="crm-field span-2">
                <span class="crm-field-label">内容</span>
                <textarea v-model="activityForm.content" class="crm-textarea" aria-label="活动内容"></textarea>
              </label>
            </div>
            <div style="margin-top: 10px;">
              <button class="crm-btn primary small" type="button" @click="submitActivity">保存活动</button>
            </div>
          </div>

          <div class="crm-timeline">
            <div
              v-for="item in timeline"
              :key="item.id"
              class="crm-timeline-item"
              :class="toneOf(item.type) ? `is-${toneOf(item.type)}` : ''"
            >
              <span class="crm-timeline-dot" aria-hidden="true"></span>
              <div class="crm-timeline-body">
                <div class="crm-timeline-title">
                  {{ item.title }}
                  <StatusBadge kind="timeline" :value="item.type" />
                </div>
                <div class="crm-timeline-meta">
                  <span>{{ item.actor || '—' }}</span>
                  <span>{{ timeText(item.at) }}</span>
                </div>
                <p v-if="item.content" class="crm-timeline-content">{{ item.content }}</p>
              </div>
            </div>
            <span v-if="!timeline.length" class="crm-muted" style="font-size: 11.5px;">暂无活动记录</span>
          </div>
        </div>
      </section>

      <p class="crm-muted" style="font-size: 10.5px;">
        360 聚合口径：商机取未结束阶段金额，报价取含税总额，合同取合同金额，发票取开票金额与未收余额；
        预测金额 = 商机金额 × 赢率（{{ percent(summary.weightedAmount && summary.pipelineAmount ? summary.weightedAmount / summary.pipelineAmount : 0) }} 综合赢率）。
      </p>
    </template>
  </div>
</template>
