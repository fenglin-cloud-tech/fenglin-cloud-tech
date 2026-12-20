<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { REMINDER_WINDOWS } from '../constants'
import { currency, dateText, dayText, integer } from '../format'

const props = defineProps({
  reminders: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  days: { type: Number, default: 30 },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['retry', 'scan', 'change-window', 'open-contract'])

const overdue = computed(() => props.reminders.filter(item => item.daysRemaining < 0))
const urgent = computed(() => props.reminders.filter(item => item.daysRemaining >= 0 && item.daysRemaining <= 7))
const totalAmount = computed(() =>
  props.reminders.reduce((total, item) => total + (Number(item.amount) || 0), 0)
)

function tone(days) {
  if (days < 0) {
    return 'is-overdue'
  }
  return days <= 7 ? 'is-urgent' : 'is-soon'
}
</script>

<template>
  <section class="grc-toolbar">
    <div class="grc-filter-row">
      <span class="grc-field-label" style="align-self: center;">提醒窗口</span>
      <button
        v-for="item in REMINDER_WINDOWS"
        :key="item.value"
        class="grc-btn small"
        :class="{ primary: days === item.value }"
        type="button"
        @click="emit('change-window', item.value)"
      >
        {{ item.label }}
      </button>
      <div class="grc-toolbar-right">
        <span class="grc-muted" style="font-size: 11px;">到期口径：合同到期日 · 含近 30 天已到期</span>
        <button v-if="canWrite" class="grc-btn small primary" type="button" @click="emit('scan')">
          扫描到期提醒
        </button>
        <button class="grc-btn small" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>
  </section>

  <StatusState v-if="loading" state="loading" title="正在汇总到期合同…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="到期提醒加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="grc-reminder-summary">
      <article class="grc-reminder-card is-urgent">
        <span>已逾期</span>
        <strong>{{ integer(overdue.length) }}</strong>
        <em>需尽快续签、终止或归档</em>
      </article>
      <article class="grc-reminder-card is-soon">
        <span>7 天内到期</span>
        <strong>{{ integer(urgent.length) }}</strong>
        <em>建议今日完成责任人确认</em>
      </article>
      <article class="grc-reminder-card is-safe">
        <span>{{ days }} 天窗口合计</span>
        <strong>{{ integer(reminders.length) }}</strong>
        <em>涉及合同金额 {{ currency(totalAmount) }}</em>
      </article>
    </section>

    <section class="grc-card">
      <header class="grc-card-head">
        <h2>到期提醒清单</h2>
        <span class="grc-head-note">{{ reminders.length }} 份 · 按剩余天数升序</span>
      </header>
      <div class="grc-card-body" style="padding: 0;">
        <StatusState
          v-if="!reminders.length"
          state="empty"
          title="当前窗口没有到期合同"
          description="可切换更长的提醒窗口，或在合同列表中查看全部合同。"
        />
        <div v-else style="overflow-x: auto;">
          <table class="grc-table grc-reminder-table" aria-label="到期提醒清单">
            <thead>
              <tr>
                <th style="width: 148px;">合同编号</th>
                <th>合同名称</th>
                <th style="width: 190px;">相对方</th>
                <th style="width: 92px;">负责人</th>
                <th class="grc-cell-amount" style="width: 128px;">合同金额</th>
                <th style="width: 112px;">到期日</th>
                <th style="width: 104px;">剩余天数</th>
                <th style="width: 88px;">状态</th>
                <th style="width: 62px;"></th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in reminders"
                :key="item.contractId"
                class="is-clickable"
                @click="emit('open-contract', item.contractId)"
              >
                <td><span class="grc-cell-no">{{ item.contractNo }}</span></td>
                <td>
                  <div class="grc-cell-main grc-cell-contract">
                    <strong>{{ item.name }}</strong>
                    <span class="grc-cell-sub">{{ item.counterpartyName }}</span>
                  </div>
                </td>
                <td>{{ item.counterpartyName || '—' }}</td>
                <td>{{ item.owner || '—' }}</td>
                <td class="grc-cell-amount grc-num">{{ currency(item.amount) }}</td>
                <td>{{ dateText(item.expireDate) }}</td>
                <td>
                  <span class="grc-days" :class="tone(item.daysRemaining)">{{ dayText(item.daysRemaining) }}</span>
                </td>
                <td><StatusBadge :value="item.status" :label="item.statusLabel" :tone="item.statusTone" /></td>
                <td class="grc-actions-cell">
                  <button class="grc-link" type="button" @click.stop="emit('open-contract', item.contractId)">
                    处理
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="grc-inline-note" style="margin: 12px;">
          <span aria-hidden="true">◆</span>
          <span>
            合同到期前 60 天由系统推送提醒给负责人；逾期合同将暂停关联付款申请，
            续签或终止后自动解除限制。
          </span>
        </div>
      </div>
    </section>
  </template>
</template>
