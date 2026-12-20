<script setup>
import StatusState from '../StatusState.vue'
import { DEALER_LEVELS, REBATE_BASIS, metaOf } from '../../constants'
import { currency, percent } from '../../format'

defineProps({
  policies: { type: Array, default: () => [] },
  rules: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry'])
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载渠道等级与政策…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else>
      <div class="crm-360-grid" style="grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));">
        <div v-for="item in policies" :key="item.id" class="crm-card">
          <div class="crm-card-head">
            <div class="crm-card-title">
              {{ item.name }}
              <span class="crm-badge" :class="metaOf(DEALER_LEVELS, item.level).tone">{{ metaOf(DEALER_LEVELS, item.level).label }}</span>
            </div>
            <span class="crm-muted" style="font-size: 11px;">{{ item.status === 'ACTIVE' ? '生效中' : '草稿' }}</span>
          </div>
          <div class="crm-card-body">
            <div class="crm-stat-grid" style="grid-template-columns: 1fr 1fr; margin-bottom: 12px;">
              <div class="crm-stat">
                <span class="crm-stat-label">返利比例</span>
                <strong class="crm-stat-value" style="font-size: 18px;">{{ percent(item.rebateRate, 1) }}</strong>
              </div>
              <div class="crm-stat">
                <span class="crm-stat-label">折扣下限</span>
                <strong class="crm-stat-value" style="font-size: 18px;">{{ percent(item.discountFloor, 0) }}</strong>
              </div>
            </div>
            <dl class="crm-facts">
              <div class="crm-fact"><dt>最低年销售</dt><dd>{{ currency(item.minAnnualSales) }}</dd></div>
              <div class="crm-fact"><dt>账期</dt><dd>{{ item.creditDays }} 天</dd></div>
              <div class="crm-fact"><dt>保证金</dt><dd>{{ currency(item.depositRequired) }}</dd></div>
            </dl>
            <div class="crm-tags" style="margin-top: 10px;">
              <span v-for="benefit in item.benefits" :key="benefit" class="crm-tag">{{ benefit }}</span>
            </div>
          </div>
        </div>
      </div>

      <div class="crm-card" style="margin-top: 18px;">
        <div class="crm-card-head">
          <div class="crm-card-title">返利规则 <em>{{ rules.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">按销售额 / 回款额 / 同比增长</span>
        </div>
        <div class="crm-card-body">
          <div v-if="rules.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 760px;">
              <thead>
                <tr>
                  <th>规则</th>
                  <th>适用等级</th>
                  <th>计算口径</th>
                  <th class="is-right">返利比例</th>
                  <th class="is-right">起算金额</th>
                  <th class="is-right">封顶金额</th>
                  <th>结算周期</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in rules" :key="item.id">
                  <td class="crm-cell-main">{{ item.name }}</td>
                  <td><span class="crm-badge" :class="metaOf(DEALER_LEVELS, item.level).tone">{{ metaOf(DEALER_LEVELS, item.level).label }}</span></td>
                  <td>{{ metaOf(REBATE_BASIS, item.basis).label }}</td>
                  <td class="is-right crm-num">{{ percent(item.rate, 1) }}</td>
                  <td class="is-right crm-num">{{ currency(item.threshold) }}</td>
                  <td class="is-right crm-num">{{ currency(item.cap) }}</td>
                  <td>{{ item.period === 'YEARLY' ? '年度' : '季度' }}</td>
                  <td>
                    <span class="crm-badge" :class="item.status === 'ACTIVE' ? 'ok' : 'gray'">
                      {{ item.status === 'ACTIVE' ? '生效中' : '草稿' }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无返利规则。</p>
        </div>
      </div>
    </template>
  </section>
</template>
