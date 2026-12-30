<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { currency, quantity as formatQuantity, round2 } from '../../format'

const props = defineProps({
  storeId: { type: String, default: '' },
  client: { type: Object, required: true }
})

const catalog = reactive({ items: [], loading: false, error: '' })
const state = reactive({ loading: false, error: '' })
const memberName = ref('')
const lines = ref([])
const result = ref(null)

let timer = null

function priceOf(item) {
  return Number(item?.unitPrice ?? item?.listPrice ?? 0)
}

function applySku(line) {
  const item = catalog.items.find(entry => entry.skuCode === line.skuCode)
  if (item) {
    line.skuName = item.skuName
    line.unitPrice = priceOf(item)
    line.quantity = line.quantity || 1
  }
}

function addLine(skuCode = '') {
  const item = catalog.items.find(entry => entry.skuCode === skuCode)
    || catalog.items.find(entry => !lines.value.some(line => line.skuCode === entry.skuCode))
  if (!item) {
    return
  }
  lines.value.push({
    skuCode: item.skuCode,
    skuName: item.skuName,
    quantity: 1,
    unitPrice: priceOf(item)
  })
}

function removeLine(index) {
  lines.value.splice(index, 1)
}

async function loadCatalog() {
  catalog.loading = true
  catalog.error = ''
  try {
    catalog.items = await props.client.catalog({}) || []
    if (!lines.value.length && catalog.items.length) {
      const first = catalog.items[0]
      lines.value.push({
        skuCode: first.skuCode,
        skuName: first.skuName,
        quantity: 2,
        unitPrice: priceOf(first)
      })
      const second = catalog.items[1]
      if (second) {
        lines.value.push({
          skuCode: second.skuCode,
          skuName: second.skuName,
          quantity: 1,
          unitPrice: priceOf(second)
        })
      }
    }
    calculate()
  } catch (error) {
    catalog.error = error.message
  } finally {
    catalog.loading = false
  }
}

async function calculate() {
  const usable = lines.value.filter(line => line.skuCode && Number(line.quantity) > 0)
  if (!usable.length) {
    result.value = null
    return
  }
  state.loading = true
  state.error = ''
  try {
    result.value = await props.client.priceCalc({
      storeId: props.storeId || undefined,
      memberId: memberName.value.trim() || undefined,
      lines: usable.map(line => ({
        skuCode: line.skuCode,
        skuName: line.skuName,
        quantity: Number(line.quantity),
        unitPrice: Number(line.unitPrice)
      }))
    })
  } catch (error) {
    result.value = null
    state.error = error.message
  } finally {
    state.loading = false
  }
}

function schedule() {
  clearTimeout(timer)
  timer = setTimeout(calculate, 180)
}

const appliedCampaigns = computed(() => {
  const map = new Map()
  ;(result.value?.lines || []).forEach(line => (line.allocations || []).forEach(item => {
    map.set(item.campaignId, {
      id: item.campaignId,
      name: item.campaignName,
      amount: round2((map.get(item.campaignId)?.amount || 0) + item.discountAmount)
    })
  }))
  return [...map.values()]
})

const lineResultMap = computed(() => {
  const map = new Map()
  ;(result.value?.lines || []).forEach(line => map.set(line.skuCode, line))
  return map
})

watch([lines, memberName, () => props.storeId], schedule, { deep: true })

onMounted(loadCatalog)
onBeforeUnmount(() => clearTimeout(timer))
</script>

<template>
  <section class="pos-page-stack">
    <div class="pos-card">
      <div class="pos-card-head">
        <div class="pos-card-title">
          价格试算与优惠分摊
          <em>POST /api/crm/pricing/calculate</em>
        </div>
        <div class="pos-actions">
          <button class="pos-btn small" type="button" :disabled="state.loading" @click="calculate">
            {{ state.loading ? '试算中…' : '重新试算' }}
          </button>
        </div>
      </div>
      <div class="pos-card-body">
        <p class="pos-hint">
          按 priority 降序执行活动，非叠加活动命中后跳过后续非叠加活动；优惠按行金额比例分摊，末行吸收尾差；
          折扣率 0.10 表示减免 10%。
        </p>

        <div class="pos-form-grid">
          <label class="pos-field">
            <span class="pos-field-label">试算门店</span>
            <input class="pos-input" type="text" :value="storeId ? '当前门店' : '未选择门店（仅全店活动生效）'" disabled />
          </label>
          <label class="pos-field">
            <span class="pos-field-label">会员（可选）</span>
            <input v-model="memberName" class="pos-input" type="text" placeholder="会员标识 / 手机号" />
          </label>
        </div>

        <div class="pos-pricing-lines">
          <div class="pos-pricing-head">
            <strong>试算商品</strong>
            <select class="pos-select" style="width: 240px;" aria-label="添加试算商品" @change="addLine($event.target.value); $event.target.value = ''">
              <option value="">＋ 添加商品</option>
              <option v-for="item in catalog.items" :key="item.skuCode" :value="item.skuCode">
                {{ item.skuName }} · {{ currency(priceOf(item)) }}
              </option>
            </select>
          </div>
          <StatusState v-if="catalog.loading" state="loading" title="正在加载商品…" />
          <StatusState v-else-if="catalog.error" state="error" :description="catalog.error" @retry="loadCatalog" />
          <StatusState v-else-if="!lines.length" state="empty" title="请添加试算商品" />
          <table v-else class="pos-table">
            <thead>
              <tr>
                <th>商品</th>
                <th class="is-right">数量</th>
                <th class="is-right">单价</th>
                <th class="is-right">行金额</th>
                <th class="is-right">优惠</th>
                <th class="is-right">净额</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(line, index) in lines" :key="index">
                <td>
                  <select v-model="line.skuCode" class="pos-select" @change="applySku(line)">
                    <option v-for="item in catalog.items" :key="item.skuCode" :value="item.skuCode">
                      {{ item.skuName }}
                    </option>
                  </select>
                  <span class="pos-cell-sub">{{ line.skuCode }}</span>
                </td>
                <td class="is-right">
                  <input v-model.number="line.quantity" class="pos-input pos-qty-input" type="number" min="1" step="1" aria-label="试算数量" />
                </td>
                <td class="is-right">
                  <input v-model.number="line.unitPrice" class="pos-input pos-price-input" type="number" min="0" step="0.01" aria-label="试算单价" />
                </td>
                <td class="is-right pos-num">{{ currency(line.quantity * line.unitPrice) }}</td>
                <td class="is-right pos-num pos-warn-text">
                  {{ lineResultMap.get(line.skuCode) ? `-${currency(lineResultMap.get(line.skuCode).discountAmount)}` : '—' }}
                </td>
                <td class="is-right pos-num">
                  {{ lineResultMap.get(line.skuCode) ? currency(lineResultMap.get(line.skuCode).netAmount) : '—' }}
                </td>
                <td class="is-right">
                  <button class="pos-link-btn" type="button" @click="removeLine(index)">删除</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <p v-if="state.error" class="pos-error">{{ state.error }}</p>
      </div>
    </div>

    <div v-if="result" class="pos-pricing-result">
      <div class="pos-stat-grid">
        <div class="pos-stat">
          <span class="pos-stat-label">商品金额</span>
          <strong class="pos-stat-value is-currency">{{ currency(result.subtotalAmount) }}</strong>
          <div class="pos-stat-foot"><span>{{ result.lines.length }} 行</span><span class="pos-muted">CNY</span></div>
        </div>
        <div class="pos-stat">
          <span class="pos-stat-label">优惠合计</span>
          <strong class="pos-stat-value is-currency pos-warn-text">-{{ currency(result.discountAmount) }}</strong>
          <div class="pos-stat-foot"><span>{{ result.appliedCampaignIds.length }} 个活动</span><span class="pos-muted">按行分摊</span></div>
        </div>
        <div class="pos-stat is-accent">
          <span class="pos-stat-label">应收合计</span>
          <strong class="pos-stat-value is-currency">{{ currency(result.totalAmount) }}</strong>
          <div class="pos-stat-foot"><span>末行吸收尾差</span><span class="pos-muted">CNY</span></div>
        </div>
        <div class="pos-stat">
          <span class="pos-stat-label">命中活动</span>
          <strong class="pos-stat-value">{{ appliedCampaigns.length }}</strong>
          <div class="pos-stat-foot"><span>按优先级降序</span><span class="pos-muted">非叠加命中后跳过</span></div>
        </div>
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">优惠分摊明细 <em>末行吸收尾差</em></div>
        </div>
        <div class="pos-card-body">
          <div v-if="appliedCampaigns.length" class="pos-promo-chips" style="margin-bottom: 12px;">
            <span class="pos-promo-label">命中活动</span>
            <span v-for="promo in appliedCampaigns" :key="promo.id" class="pos-chip">
              {{ promo.name }} <em>-{{ currency(promo.amount) }}</em>
            </span>
          </div>
          <div v-else class="pos-hint">当前商品与门店未命中任何生效促销。</div>
          <table class="pos-table">
            <thead>
              <tr>
                <th>商品</th>
                <th class="is-right">数量</th>
                <th class="is-right">行金额</th>
                <th class="is-right">优惠</th>
                <th class="is-right">净额</th>
                <th>分摊来源</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in result.lines" :key="line.skuCode">
                <td>
                  <span class="pos-cell-main">{{ line.skuName }}</span>
                  <span class="pos-cell-sub">{{ line.skuCode }}</span>
                </td>
                <td class="is-right pos-num">{{ formatQuantity(line.quantity) }}</td>
                <td class="is-right pos-num">{{ currency(line.lineAmount) }}</td>
                <td class="is-right pos-num pos-warn-text">-{{ currency(line.discountAmount) }}</td>
                <td class="is-right pos-num">{{ currency(line.netAmount) }}</td>
                <td>
                  <div v-if="line.allocations?.length" class="pos-rule-list">
                    <span v-for="item in line.allocations" :key="`${item.campaignId}-${item.ruleId}`" class="pos-chip">
                      {{ item.campaignName }} -{{ currency(item.discountAmount) }}
                    </span>
                  </div>
                  <span v-else class="pos-muted">—</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </section>
</template>
