<script setup>
import { computed, onMounted, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import StatusState from '../StatusState.vue'
import { currency } from '../../format'

const props = defineProps({
  client: { type: Object, required: true },
  channels: { type: Array, default: () => [] },
  stores: { type: Array, default: () => [] },
  defaultStoreId: { type: String, default: '' },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const catalog = reactive({ items: [], loading: false })
const form = reactive({
  externalOrderNo: '',
  channelCode: props.channels[0]?.channelCode || '',
  memberName: '',
  receiverName: '',
  receiverPhone: '',
  receiverAddress: '',
  pickupRequired: false,
  storeId: props.defaultStoreId || '',
  remark: '',
  lines: []
})
const errors = reactive({ text: '' })

function priceOf(item) {
  return Number(item?.unitPrice ?? item?.listPrice ?? 0)
}

function applySku(line) {
  const item = catalog.items.find(entry => entry.skuCode === line.skuCode)
  if (item) {
    line.skuName = item.skuName
    line.unitPrice = priceOf(item)
  }
}

function addLine() {
  const item = catalog.items.find(entry => !form.lines.some(line => line.skuCode === entry.skuCode))
  if (!item) {
    return
  }
  form.lines.push({
    skuCode: item.skuCode,
    skuName: item.skuName,
    quantity: 1,
    unitPrice: priceOf(item)
  })
}

function removeLine(index) {
  form.lines.splice(index, 1)
}

async function loadCatalog() {
  catalog.loading = true
  try {
    catalog.items = await props.client.catalog({}) || []
    if (!form.lines.length && catalog.items.length) {
      addLine()
    }
  } catch {
    catalog.items = []
  } finally {
    catalog.loading = false
  }
}

onMounted(loadCatalog)

const totalAmount = computed(() => form.lines.reduce(
  (sum, line) => sum + (Number(line.quantity) || 0) * (Number(line.unitPrice) || 0), 0))

function submit() {
  errors.text = ''
  if (!form.externalOrderNo.trim()) {
    errors.text = '请填写外部订单号'
    return
  }
  if (!form.channelCode) {
    errors.text = '请选择接入渠道'
    return
  }
  const lines = form.lines.filter(line => line.skuCode && Number(line.quantity) > 0)
  if (!lines.length) {
    errors.text = '请至少添加一行有效商品'
    return
  }
  emit('submit', {
    externalOrderNo: form.externalOrderNo.trim(),
    channelCode: form.channelCode,
    memberName: form.memberName.trim(),
    receiverName: form.receiverName.trim(),
    receiverPhone: form.receiverPhone.trim(),
    receiverAddress: form.pickupRequired ? '到店自提' : form.receiverAddress.trim(),
    pickupRequired: form.pickupRequired,
    storeId: form.storeId || undefined,
    remark: form.remark.trim(),
    lines: lines.map(line => ({
      skuCode: line.skuCode,
      skuName: line.skuName,
      quantity: Number(line.quantity),
      unitPrice: Number(line.unitPrice)
    }))
  })
}
</script>

<template>
  <ModalShell
    title="接入外部订单"
    subtitle="channelCode + externalOrderNo 幂等，重复推送返回原单"
    width="820px"
    @close="emit('close')"
  >
    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">外部订单号 *</span>
        <input v-model="form.externalOrderNo" class="pos-input" type="text" placeholder="如：TM2026122000999" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">接入渠道 *</span>
        <select v-model="form.channelCode" class="pos-select">
          <option value="">请选择渠道</option>
          <option v-for="item in channels" :key="item.id" :value="item.channelCode">
            {{ item.channelName }} · {{ item.channelCode }}
          </option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">收货人</span>
        <input v-model="form.receiverName" class="pos-input" type="text" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">联系电话</span>
        <input v-model="form.receiverPhone" class="pos-input" type="text" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">履约门店（可空）</span>
        <select v-model="form.storeId" class="pos-select">
          <option value="">由路由算法选择</option>
          <option v-for="store in stores" :key="store.id" :value="store.id">{{ store.name }}</option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">会员</span>
        <input v-model="form.memberName" class="pos-input" type="text" placeholder="会员姓名 / 标识" />
      </label>
      <label v-if="!form.pickupRequired" class="pos-field span-2">
        <span class="pos-field-label">收货地址</span>
        <input v-model="form.receiverAddress" class="pos-input" type="text" />
      </label>
      <label class="pos-field span-2">
        <span class="pos-check">
          <input v-model="form.pickupRequired" type="checkbox" />
          门店自提（接入时生成自提码，履约完成后到店核销）
        </span>
      </label>
    </div>

    <div class="pos-pricing-lines">
      <div class="pos-pricing-head">
        <strong>订单商品</strong>
        <div class="pos-actions">
          <span class="pos-muted">合计 {{ currency(totalAmount) }}</span>
          <button class="pos-btn small" type="button" @click="addLine">添加商品</button>
        </div>
      </div>
      <StatusState v-if="catalog.loading" state="loading" title="正在加载商品…" />
      <table v-else-if="form.lines.length" class="pos-table">
        <thead>
          <tr>
            <th>商品</th>
            <th class="is-right">数量</th>
            <th class="is-right">单价</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(line, index) in form.lines" :key="index">
            <td>
              <select v-model="line.skuCode" class="pos-select" @change="applySku(line)">
                <option v-for="item in catalog.items" :key="item.skuCode" :value="item.skuCode">
                  {{ item.skuName }} · {{ item.skuCode }}
                </option>
              </select>
            </td>
            <td class="is-right">
              <input v-model.number="line.quantity" class="pos-input pos-qty-input" type="number" min="1" step="1" aria-label="外部订单商品数量" />
            </td>
            <td class="is-right">
              <input v-model.number="line.unitPrice" class="pos-input pos-price-input" type="number" min="0" step="0.01" aria-label="外部订单商品单价" />
            </td>
            <td class="is-right">
              <button class="pos-link-btn" type="button" @click="removeLine(index)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <StatusState v-else state="empty" title="请添加订单商品" />
    </div>

    <label class="pos-field" style="margin-top: 12px;">
      <span class="pos-field-label">备注</span>
      <input v-model="form.remark" class="pos-input" type="text" placeholder="渠道备注 / 特殊要求" />
    </label>
    <p v-if="errors.text" class="pos-error">{{ errors.text }}</p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">接入后订单状态为已接单，可继续路由锁库或拆单</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '接入中…' : '接入订单' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
