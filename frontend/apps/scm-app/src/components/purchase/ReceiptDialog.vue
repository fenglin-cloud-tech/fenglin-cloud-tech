<script setup>
import { computed, reactive, ref } from 'vue'
import { currency, quantity, today } from '../../format'

const props = defineProps({
  order: { type: Object, required: true },
  warehouses: { type: Array, default: () => [] },
  mode: { type: String, default: 'receipt' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const isReturn = computed(() => props.mode === 'return')

const lines = reactive((props.order.lines || []).map(line => ({
  lineId: line.id,
  materialId: line.materialId,
  materialCode: line.materialCode,
  materialName: line.materialName,
  unit: line.unit,
  ordered: Number(line.quantity || 0),
  received: Number(line.receivedQty || 0),
  returned: Number(line.returnedQty || 0),
  unitPrice: Number(line.unitPrice || 0),
  remaining: Number(line.quantity || 0) - Number(line.receivedQty || 0),
  returnable: Number(line.receivedQty || 0) - Number(line.returnedQty || 0),
  quantity: 0
})))

const form = reactive({
  date: today(),
  warehouseId: props.order.warehouseId || props.warehouses[0]?.id || '',
  remark: ''
})
const error = ref('')
const saving = ref(false)

const total = computed(() => lines.reduce((sum, line) =>
  sum + Number(line.quantity || 0) * Number(line.unitPrice || 0), 0))

async function submit() {
  error.value = ''
  if (!form.warehouseId) {
    error.value = '请选择收货仓库'
    return
  }
  const payloadLines = lines
    .filter(line => Number(line.quantity) > 0)
    .map(line => ({ lineId: line.lineId, materialId: line.materialId, quantity: Number(line.quantity) }))
  if (!payloadLines.length) {
    error.value = isReturn.value ? '请填写要退货的数量' : '请填写要收货的数量'
    return
  }
  const invalid = lines.find(line => Number(line.quantity) > (isReturn.value ? line.returnable : line.remaining))
  if (invalid) {
    error.value = `${invalid.materialName} 数量超过${isReturn.value ? '可退' : '未收'}数量`
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({
      date: form.date,
      warehouseId: form.warehouseId,
      remark: form.remark || (isReturn.value ? '采购退货' : '采购收货'),
      lines: payloadLines
    })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || (isReturn.value ? '退货失败' : '收货失败')
  } finally {
    saving.value = false
  }
}

function fillAll() {
  lines.forEach(line => {
    line.quantity = isReturn.value ? line.returnable : line.remaining
  })
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" :aria-label="isReturn ? '采购退货' : '采购收货'">
    <div class="scm-dialog wide">
      <header class="scm-dialog-head">
        <div>
          <h2>{{ isReturn ? '采购退货' : '采购收货' }}</h2>
          <p>
            {{ isReturn
              ? '按已收货数量办理退货，出库成本按移动加权平均成本计量。'
              : '收货入库将更新库存并重算移动加权平均成本，支持分批收货。' }}
          </p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>

        <div class="scm-dialog-summary">
          <div><span>采购订单</span><strong class="scm-num">{{ order.no }}</strong></div>
          <div><span>供应商</span><strong>{{ order.supplierName }}</strong></div>
          <label class="scm-field" style="display: inline-flex; gap: 6px; align-items: center;">
            <span>收货仓库</span>
            <select v-model="form.warehouseId" class="scm-select" aria-label="收货仓库">
              <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
        </div>

        <div class="scm-form-grid" style="margin-bottom: 14px;">
          <label class="scm-field">
            <span class="scm-field-label">{{ isReturn ? '退货日期' : '收货日期' }}</span>
            <input v-model="form.date" class="scm-input" type="date" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">备注</span>
            <input v-model="form.remark" class="scm-input" :placeholder="isReturn ? '退货原因' : '到货批次与质检说明'" />
          </label>
        </div>

        <div class="scm-form-section-title">
          明细数量
          <button class="scm-btn small" type="button" @click="fillAll">
            {{ isReturn ? '全部可退' : '全部未收' }}
          </button>
        </div>

        <div class="scm-table-wrap">
          <table class="scm-mini-table">
            <thead>
              <tr>
                <th>物料</th>
                <th class="scm-cell-amount">订单数量</th>
                <th class="scm-cell-amount">{{ isReturn ? '可退数量' : '未收数量' }}</th>
                <th class="scm-cell-amount">{{ isReturn ? '退货数量' : '收货数量' }}</th>
                <th class="scm-cell-amount">单价</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in lines" :key="line.lineId">
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ line.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ line.materialCode }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ quantity(line.ordered) }} {{ line.unit }}</td>
                <td class="scm-cell-amount scm-num">
                  {{ isReturn ? quantity(line.returnable) : quantity(line.remaining) }} {{ line.unit }}
                </td>
                <td class="scm-cell-amount">
                  <input
                    v-model.number="line.quantity"
                    class="scm-input scm-input-sm"
                    type="number"
                    min="0"
                    :max="isReturn ? line.returnable : line.remaining"
                    :aria-label="`${line.materialName}${isReturn ? '退货' : '收货'}数量`"
                  />
                </td>
                <td class="scm-cell-amount scm-num">{{ currency(line.unitPrice) }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="scm-line-total">
          <span>本次{{ isReturn ? '退货' : '收货' }}金额</span>
          <strong class="scm-num">{{ currency(total) }}</strong>
        </div>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">
          {{ isReturn ? '退货将回写订单已退数量并生成退货出库流水。' : '收货将回写订单已收数量并生成入库流水。' }}
        </span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button
            class="scm-btn"
            :class="isReturn ? 'danger' : 'primary'"
            type="button"
            :disabled="saving"
            @click="submit"
          >
            {{ saving ? '提交中…' : (isReturn ? '确认退货' : '确认收货') }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
