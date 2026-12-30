<script setup>
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { RECON_STATUSES } from '../../constants'
import { currency, dateText, quantity as formatQuantity, timeText } from '../../format'

const props = defineProps({
  recon: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'confirm'])
</script>

<template>
  <div>
    <StatusState v-if="loading" state="loading" title="正在加载对账单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <div v-else-if="recon" class="pos-stack">
      <div class="pos-order-facts">
        <div class="pos-fact">
          <span>对账状态</span>
          <StatusBadge :status="recon.status" :label="recon.statusLabel" :dictionary="RECON_STATUSES" />
        </div>
        <div class="pos-fact"><span>门店</span><b>{{ recon.storeName }}</b></div>
        <div class="pos-fact"><span>营业日</span><b>{{ dateText(recon.businessDate) }}</b></div>
        <div class="pos-fact"><span>SKU 数</span><b>{{ recon.lineCount }}</b></div>
        <div class="pos-fact"><span>差异数量</span><b>{{ formatQuantity(recon.diffQuantity) }}</b></div>
        <div class="pos-fact"><span>差异金额</span><b>{{ currency(recon.diffAmount) }}</b></div>
        <div class="pos-fact"><span>创建</span><b>{{ recon.createdBy || '—' }} · {{ timeText(recon.createdAt) }}</b></div>
        <div class="pos-fact"><span>确认</span><b>{{ recon.confirmedBy || '—' }} · {{ timeText(recon.confirmedAt) }}</b></div>
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">对账明细 <em>{{ recon.lines.length }} 行</em></div>
          <div class="pos-actions">
            <button
              v-if="actions.confirm?.visible"
              class="pos-btn primary small"
              type="button"
              :disabled="recon.status !== 'DRAFT'"
              :title="recon.status !== 'DRAFT' ? '该对账单已确认' : ''"
              @click="emit('confirm')"
            >确认并回写库存</button>
          </div>
        </div>
        <div class="pos-card-body">
          <table class="pos-table" style="min-width: 760px;">
            <thead>
              <tr>
                <th>SKU / 商品</th>
                <th class="is-right">系统数量</th>
                <th class="is-right">渠道数量</th>
                <th class="is-right">差异数量</th>
                <th class="is-right">单位成本</th>
                <th class="is-right">差异金额</th>
                <th>差异原因</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in recon.lines" :key="line.id">
                <td>
                  <span class="pos-cell-main">{{ line.skuName }}</span>
                  <span class="pos-cell-sub">{{ line.skuCode }}</span>
                </td>
                <td class="is-right pos-num">{{ formatQuantity(line.systemQuantity) }}</td>
                <td class="is-right pos-num">{{ formatQuantity(line.channelQuantity) }}</td>
                <td class="is-right pos-num" :class="Number(line.diffQuantity) === 0 ? 'pos-ok-text' : 'pos-danger-text'">
                  {{ formatQuantity(line.diffQuantity) }}
                </td>
                <td class="is-right pos-num">{{ currency(line.unitCost) }}</td>
                <td class="is-right pos-num">{{ currency(line.diffAmount) }}</td>
                <td>{{ line.reason || '—' }}</td>
              </tr>
            </tbody>
          </table>
          <p class="pos-hint">
            渠道数量低于已预留数量时确认将被拒绝（409），需先处理全渠道锁定库存。
            {{ recon.remark ? `备注：${recon.remark}` : '' }}
          </p>
        </div>
      </div>
    </div>
  </div>
</template>
