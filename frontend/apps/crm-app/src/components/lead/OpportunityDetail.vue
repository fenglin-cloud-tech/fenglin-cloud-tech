<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import {
  COMPETITOR_THREATS,
  LOSS_REASONS,
  OPEN_STAGES,
  OPPORTUNITY_STAGES,
  WIN_REASONS
} from '../../constants'
import { currency, dateText, percent } from '../../format'

const props = defineProps({
  opportunity: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'advance', 'update-probability', 'close-opp', 'add-competitor'])

const probabilityInput = ref(null)
const closeForm = reactive({ result: 'WON', reason: '', note: '' })
const competitorForm = reactive({ name: '', threat: 'MEDIUM', note: '' })
const addingCompetitor = ref(false)

const open = computed(() => !['WON', 'LOST'].includes(props.opportunity?.stage))
const stageIndex = computed(() => OPEN_STAGES.indexOf(props.opportunity?.stage))
const reasonOptions = computed(() => (closeForm.result === 'WON' ? WIN_REASONS : LOSS_REASONS))

function reasonLabel(value) {
  return [...WIN_REASONS, ...LOSS_REASONS].find(item => item.value === value)?.label || value || '—'
}

function stageLabel(value) {
  return OPPORTUNITY_STAGES.find(item => item.value === value)?.label || value
}

function saveProbability() {
  if (probabilityInput.value === null || probabilityInput.value === '' || Number.isNaN(Number(probabilityInput.value))) {
    return
  }
  emit('update-probability', Number(probabilityInput.value) / 100)
}

function submitClose() {
  if (!closeForm.reason) {
    return
  }
  emit('close-opp', { result: closeForm.result, reason: closeForm.reason, note: closeForm.note })
  closeForm.reason = ''
  closeForm.note = ''
}

function submitCompetitor() {
  if (!competitorForm.name.trim()) {
    return
  }
  emit('add-competitor', { ...competitorForm })
  competitorForm.name = ''
  competitorForm.note = ''
  competitorForm.threat = 'MEDIUM'
  addingCompetitor.value = false
}
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载商机详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="opportunity">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ opportunity.name }}
            <StatusBadge kind="stage" :value="opportunity.stage" />
          </div>
          <span class="crm-cell-no">{{ opportunity.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="grid-template-columns: repeat(3, minmax(0, 1fr)); margin-bottom: 14px;">
            <div class="crm-stat">
              <span class="crm-stat-label">商机金额</span>
              <strong class="crm-stat-value is-currency">{{ currency(opportunity.amount) }}</strong>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">赢率</span>
              <strong class="crm-stat-value">{{ percent(opportunity.probability, 0) }}</strong>
            </div>
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">加权预测</span>
              <strong class="crm-stat-value is-currency">{{ currency(opportunity.weightedAmount) }}</strong>
            </div>
          </div>

          <dl class="crm-facts">
            <div class="crm-fact"><dt>关联客户</dt><dd>{{ opportunity.accountName || '—' }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ opportunity.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>预计成交日期</dt><dd>{{ dateText(opportunity.expectedCloseDate) }}</dd></div>
            <div class="crm-fact"><dt>商机来源</dt><dd>{{ opportunity.source || '—' }}</dd></div>
            <div class="crm-fact"><dt>创建时间</dt><dd>{{ dateText(opportunity.createdAt) }}</dd></div>
            <div class="crm-fact"><dt>最近更新</dt><dd>{{ dateText(opportunity.updatedAt) }}</dd></div>
          </dl>

          <div class="crm-timeline" style="margin-top: 16px;">
            <div
              v-for="(stage, index) in OPPORTUNITY_STAGES.filter(item => item.value !== 'LOST')"
              :key="stage.value"
              class="crm-timeline-item"
              :class="opportunity.stage === stage.value ? 'is-copper' : (index < stageIndex ? 'is-ok' : '')"
            >
              <span class="crm-timeline-dot" aria-hidden="true"></span>
              <div class="crm-timeline-body">
                <div class="crm-timeline-title">
                  {{ stage.label }}
                  <span class="crm-muted" style="font-weight: 400; font-size: 11px;">默认赢率 {{ percent(stage.probability, 0) }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section v-if="open" class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">阶段推进与概率</div>
        </div>
        <div class="crm-card-body">
          <div style="display: flex; align-items: flex-end; gap: 10px; flex-wrap: wrap;">
            <label class="crm-field" style="max-width: 160px;">
              <span class="crm-field-label">赢率（%）</span>
              <input
                v-model.number="probabilityInput"
                class="crm-input"
                type="number"
                min="0"
                max="100"
                step="5"
                :placeholder="String(Math.round(Number(opportunity.probability || 0) * 100))"
                aria-label="调整赢率"
              />
            </label>
            <button
              v-if="actions.advance?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.advance.allowed"
              :title="actions.advance.reason"
              @click="saveProbability"
            >
              保存赢率
            </button>
            <div class="crm-actions" style="margin-left: auto;">
              <button
                v-for="stage in OPEN_STAGES.slice(stageIndex + 1)"
                :key="stage"
                v-show="actions.advance?.visible"
                class="crm-btn primary small"
                type="button"
                :disabled="!actions.advance.allowed"
                :title="actions.advance.reason"
                @click="emit('advance', stage)"
              >
                推进至{{ stageLabel(stage) }}
              </button>
            </div>
          </div>
          <p v-if="!actions.advance?.visible" class="crm-muted" style="margin: 10px 0 0; font-size: 11.5px;">
            {{ actions.advance?.reason }}
          </p>
        </div>
      </section>

      <section v-if="open" class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">赢输判定 <em>结单必须填写原因</em></div>
        </div>
        <div class="crm-card-body">
          <template v-if="actions.close?.visible">
            <div class="crm-form-grid">
              <label class="crm-field">
                <span class="crm-field-label">判定结果</span>
                <select v-model="closeForm.result" class="crm-select" aria-label="判定结果">
                  <option value="WON">赢单</option>
                  <option value="LOST">输单</option>
                </select>
              </label>
              <label class="crm-field">
                <span class="crm-field-label">原因 *</span>
                <select v-model="closeForm.reason" class="crm-select" aria-label="赢输原因">
                  <option value="">请选择原因</option>
                  <option v-for="item in reasonOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
              </label>
              <label class="crm-field span-2">
                <span class="crm-field-label">补充说明</span>
                <textarea v-model="closeForm.note" class="crm-textarea" aria-label="赢输补充说明"></textarea>
              </label>
            </div>
            <div class="crm-actions" style="justify-content: flex-start; margin-top: 12px;">
              <button
                class="crm-btn copper small"
                type="button"
                :disabled="!actions.close.allowed || !closeForm.reason"
                :title="actions.close.reason"
                @click="submitClose"
              >
                提交判定
              </button>
              <span class="crm-muted" style="font-size: 11px;">
                判定后商机进入{{ closeForm.result === 'WON' ? '赢单' : '输单' }}阶段并计入赢单率。
              </span>
            </div>
          </template>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">
            {{ actions.close?.reason }}
          </p>
        </div>
      </section>

      <section v-else class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">结单结果</div>
        </div>
        <div class="crm-card-body">
          <div class="crm-sign-box" :style="opportunity.stage === 'LOST' ? 'border-color: rgba(178,63,54,.4); background: rgba(178,63,54,.05);' : ''">
            <strong>{{ opportunity.stage === 'WON' ? '赢单' : '输单' }}</strong>
            <p class="crm-muted" style="margin: 6px 0 0; font-size: 12px;">
              原因：{{ reasonLabel(opportunity.stage === 'WON' ? opportunity.winReason : opportunity.lossReason) }}
            </p>
            <p v-if="opportunity.closeNote" class="crm-muted" style="margin: 2px 0 0; font-size: 11.5px;">
              {{ opportunity.closeNote }}
            </p>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">竞争对手 <em>{{ opportunity.competitors?.length || 0 }} 家</em></div>
          <button
            v-if="actions.competitor?.visible && open"
            class="crm-btn small"
            type="button"
            @click="addingCompetitor = !addingCompetitor"
          >
            {{ addingCompetitor ? '取消' : '新增竞争对手' }}
          </button>
        </div>
        <div class="crm-card-body">
          <div v-if="addingCompetitor" class="crm-card" style="padding: 12px; margin-bottom: 12px; box-shadow: none;">
            <div class="crm-form-grid">
              <label class="crm-field">
                <span class="crm-field-label">名称 *</span>
                <input v-model="competitorForm.name" class="crm-input" aria-label="竞争对手名称" />
              </label>
              <label class="crm-field">
                <span class="crm-field-label">威胁程度</span>
                <select v-model="competitorForm.threat" class="crm-select" aria-label="威胁程度">
                  <option v-for="item in COMPETITOR_THREATS" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
              </label>
              <label class="crm-field span-2">
                <span class="crm-field-label">说明</span>
                <input v-model="competitorForm.note" class="crm-input" aria-label="竞争对手说明" />
              </label>
            </div>
            <div style="margin-top: 10px;">
              <button class="crm-btn primary small" type="button" @click="submitCompetitor">保存竞争对手</button>
            </div>
          </div>

          <div class="crm-contact-list">
            <div v-for="item in opportunity.competitors" :key="item.name" class="crm-contact">
              <div>
                <div class="crm-contact-name">{{ item.name }}</div>
                <div class="crm-contact-meta">{{ item.note || '暂无说明' }}</div>
              </div>
              <StatusBadge kind="threat" :value="item.threat" />
            </div>
            <span v-if="!opportunity.competitors?.length" class="crm-muted" style="font-size: 11.5px;">
              暂未登记竞争对手，建议在方案报价阶段补充。
            </span>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
