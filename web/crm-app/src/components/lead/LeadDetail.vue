<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { INDUSTRIES, LEAD_SOURCES, metaOf } from '../../constants'
import { compactCurrency, currency, dateText, timeText } from '../../format'

const props = defineProps({
  lead: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'edit', 'convert', 'close-lead', 'open-opportunity'])

const sourceLabel = computed(() => metaOf(LEAD_SOURCES, props.lead?.source).label)
const industryLabel = computed(() => metaOf(INDUSTRIES, props.lead?.industry).label)
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载线索详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="lead">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ lead.name }}
            <StatusBadge kind="lead" :value="lead.status" />
          </div>
          <span class="crm-cell-no">{{ lead.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-health" style="margin-bottom: 14px;">
            <span class="crm-muted" style="font-size: 11px;">线索评分</span>
            <div class="crm-health-bar"><span :style="`width: ${Math.min(100, lead.score || 0)}%`"></span></div>
            <strong class="crm-num">{{ lead.score }} / 100</strong>
          </div>
          <dl class="crm-facts">
            <div class="crm-fact"><dt>公司名称</dt><dd>{{ lead.company || '—' }}</dd></div>
            <div class="crm-fact"><dt>联系人</dt><dd>{{ lead.contactName }} {{ lead.title ? `（${lead.title}）` : '' }}</dd></div>
            <div class="crm-fact"><dt>联系电话</dt><dd>{{ lead.phone || '—' }}</dd></div>
            <div class="crm-fact"><dt>邮箱</dt><dd>{{ lead.email || '—' }}</dd></div>
            <div class="crm-fact"><dt>线索来源</dt><dd>{{ sourceLabel }}</dd></div>
            <div class="crm-fact"><dt>所属行业</dt><dd>{{ industryLabel }}</dd></div>
            <div class="crm-fact"><dt>区域</dt><dd>{{ lead.region || '—' }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ lead.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>预估金额</dt><dd>{{ currency(lead.estimatedAmount) }}</dd></div>
            <div class="crm-fact"><dt>创建 / 更新</dt><dd>{{ dateText(lead.createdAt) }} / {{ dateText(lead.updatedAt) }}</dd></div>
            <div v-if="lead.accountName" class="crm-fact span-2"><dt>已转客户</dt><dd>{{ lead.accountName }}</dd></div>
          </dl>
          <p v-if="lead.remark" class="crm-muted" style="margin: 12px 0 0; font-size: 12px;">{{ lead.remark }}</p>

          <div class="crm-actions" style="justify-content: flex-start; margin-top: 16px;">
            <button
              v-if="actions.edit?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.edit.allowed"
              :title="actions.edit.reason"
              @click="emit('edit', lead)"
            >
              编辑线索
            </button>
            <button
              v-if="actions.convert?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.convert.allowed"
              :title="actions.convert.reason"
              @click="emit('convert', lead)"
            >
              转客户
            </button>
            <button
              v-if="actions.close?.visible"
              class="crm-btn danger small"
              type="button"
              :disabled="!actions.close.allowed"
              :title="actions.close.reason"
              @click="emit('close-lead', lead)"
            >
              标记失效
            </button>
            <span v-if="!actions.convert?.visible" class="crm-muted" style="font-size: 11px;">
              {{ actions.convert?.reason }}
            </span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">关联商机 <em>{{ lead.opportunities?.length || 0 }} 个</em></div>
        </div>
        <div class="crm-card-body">
          <div v-if="lead.opportunities?.length" class="crm-mini-list">
            <button
              v-for="item in lead.opportunities"
              :key="item.id"
              class="crm-mini-row"
              type="button"
              style="border: 0; cursor: pointer; text-align: left;"
              @click="emit('open-opportunity', item)"
            >
              <span>{{ item.name }}</span>
              <span style="display: flex; gap: 8px; align-items: center;">
                <StatusBadge kind="stage" :value="item.stage" />
                <span class="crm-num">{{ compactCurrency(item.amount) }}</span>
              </span>
            </button>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 12px;">
            暂未关联商机。线索转为客户后，可在商机看板中新建并关联该客户。
          </p>
          <p class="crm-hint">最近更新：{{ timeText(lead.updatedAt) }}</p>
        </div>
      </section>
    </template>
  </div>
</template>
