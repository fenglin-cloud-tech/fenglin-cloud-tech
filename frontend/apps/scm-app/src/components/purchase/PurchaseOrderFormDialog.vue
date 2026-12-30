<script setup>
import { computed, reactive, ref } from 'vue'
import { PAYMENT_TERMS } from '../../constants'
import { addDays, currency, round2, today } from '../../format'

const props = defineProps({
  suppliers: { type: Array, default: () => [] },
  materials: { type: Array, default: () => [] },
  warehouses: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true },
  prefill: { type: Object, default: null }
})

const emit = defineEmits(['close', 'submitted'])

function lineFrom(material, source = '') {
  if (!material) {
    return { key: `line_${Date.now()}_${Math.random()}`, materialId: '', quantity: 1, unitPrice: 0, priceSource: source }
  }
  return {
    key: `line_${Date.now()}_${Math.random()}`,
    materialId: material.id,
    quantity: Number(material.quantity || 1),
    unitPrice: Number(material.unitPrice || material.standardCost || 0),
    priceSource: material.priceSource || source || '手工录入'
  }
}

const initialLines = (props.prefill?.lines || []).map(line => lineFrom({
  id: line.materialId,
  quantity: line.quantity,
  unitPrice: line.estimatedPrice,
  priceSource: '请购估算价'
}))

const form = reactive({
  supplierId: props.prefill?.supplierId || '',
  department: props.prefill?.department || props.departments[0] || '',
  buyer: props.prefill?.buyer || '',
  orderDate: today(),
  expectedDate: addDays(today(), 14),
  warehouseId: props.warehouses[0]?.id || '',
  taxRate: 0.13,
  paymentTerm: 'NET_30',
  sourceRequisitionNo: props.prefill?.sourceRequisitionNo || '',
  remark: props.prefill?.remark || '',
  lines: initialLines.length ? initialLines : [lineFrom()]
})

const error = ref('')
const saving = ref(false)

const selectedSupplier = computed(() => props.suppliers.find(item => item.id === form.supplierId) || null)
const totalAmount = computed(() => round2(form.lines.reduce((total, line) =>
  total + Number(line.quantity || 0) * Number(line.unitPrice || 0), 0)))
const taxAmount = computed(() => round2(totalAmount.value * Number(form.taxRate || 0)))
const grandTotal = computed(() => round2(totalAmount.value + taxAmount.value))

function materialOf(id) {
  return props.materials.find(item => item.id === id)
}

function addLine() {
  form.lines.push(lineFrom())
}

function removeLine(index) {
  if (form.lines.length === 1) {
    return
  }
  form.lines.splice(index, 1)
}

function onMaterialChange(line) {
  const material = materialOf(line.materialId)
  if (material) {
    line.unitPrice = Number(material.standardCost || 0)
    line.priceSource = '物料标准成本'
  }
}

function onSupplierChange() {
  if (selectedSupplier.value) {
    form.paymentTerm = selectedSupplier.value.paymentTerm || form.paymentTerm
  }
}

async function submit() {
  error.value = ''
  if (!form.supplierId) {
    error.value = '请选择供应商'
    return
  }
  if (selectedSupplier.value && selectedSupplier.value.status !== 'ACTIVE') {
    error.value = '所选供应商非合格在册状态，不可下单'
    return
  }
  if (!form.warehouseId) {
    error.value = '请选择收货仓库'
    return
  }
  const validLines = form.lines.filter(line => line.materialId && Number(line.quantity) > 0)
  if (!validLines.length) {
    error.value = '请至少填写一行有效采购明细'
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({
      ...form,
      lines: validLines.map(line => {
        const material = materialOf(line.materialId)
        return {
          materialId: line.materialId,
          materialCode: material?.code || '',
          materialName: material?.name || '',
          spec: material?.spec || '',
          unit: material?.unit || '',
          quantity: Number(line.quantity),
          unitPrice: Number(line.unitPrice),
          priceSource: line.priceSource
        }
      })
    })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '采购订单保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建采购订单">
    <div class="scm-dialog wide">
      <header class="scm-dialog-head">
        <div>
          <h2>新建采购订单</h2>
          <p>仅合格在册供应商可下单；订单保存为草稿，提交后进入采购审批。</p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>

        <div class="scm-form-grid">
          <label class="scm-field span-2">
            <span class="scm-field-label scm-required">供应商</span>
            <select v-model="form.supplierId" class="scm-select" @change="onSupplierChange">
              <option value="">选择供应商</option>
              <option
                v-for="item in suppliers"
                :key="item.id"
                :value="item.id"
                :disabled="item.status !== 'ACTIVE'"
              >
                {{ item.name }}（{{ item.status === 'ACTIVE' ? '合格在册' : item.status === 'FROZEN' ? '已冻结' : item.status }}）
              </option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">申请部门</span>
            <select v-model="form.department" class="scm-select">
              <option v-for="item in departments" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">采购员</span>
            <input v-model="form.buyer" class="scm-input" placeholder="默认当前用户" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">下单日期</span>
            <input v-model="form.orderDate" class="scm-input" type="date" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">预计交期</span>
            <input v-model="form.expectedDate" class="scm-input" type="date" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label scm-required">收货仓库</span>
            <select v-model="form.warehouseId" class="scm-select">
              <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">付款条件</span>
            <select v-model="form.paymentTerm" class="scm-select">
              <option v-for="item in PAYMENT_TERMS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">税率</span>
            <select v-model.number="form.taxRate" class="scm-select">
              <option :value="0.13">13%</option>
              <option :value="0.09">9%</option>
              <option :value="0.06">6%</option>
              <option :value="0.03">3%</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">来源请购单</span>
            <input v-model="form.sourceRequisitionNo" class="scm-input" placeholder="可选" />
          </label>
        </div>

        <p v-if="selectedSupplier" class="scm-inline-note" style="margin-top: 12px;">
          供应商分类 {{ selectedSupplier.category }} · 等级 {{ selectedSupplier.grade }} · 绩效
          {{ selectedSupplier.performanceScore ? selectedSupplier.performanceScore.toFixed(1) : '—' }} 分
          · 准时交付率 {{ Math.round(Number(selectedSupplier.onTimeRate || 0) * 1000) / 10 }}%
        </p>

        <div class="scm-form-section-title">
          采购明细
          <button class="scm-btn small" type="button" @click="addLine">添加物料</button>
        </div>
        <div class="scm-line-editor">
          <div v-for="(line, index) in form.lines" :key="line.key" class="scm-line-row">
            <select v-model="line.materialId" class="scm-select" aria-label="选择物料" @change="onMaterialChange(line)">
              <option value="">选择物料</option>
              <option v-for="material in materials" :key="material.id" :value="material.id">
                {{ material.code }} · {{ material.name }}
              </option>
            </select>
            <input v-model.number="line.quantity" class="scm-input" type="number" min="0" step="1" aria-label="采购数量" />
            <input v-model.number="line.unitPrice" class="scm-input" type="number" min="0" step="0.01" aria-label="采购单价" />
            <span class="scm-line-amount scm-num">{{ currency(Number(line.quantity || 0) * Number(line.unitPrice || 0)) }}</span>
            <button class="scm-btn small danger" type="button" :disabled="form.lines.length === 1" @click="removeLine(index)">删除</button>
          </div>
        </div>
        <div class="scm-line-total">
          <span>未税 {{ currency(totalAmount) }} · 税额 {{ currency(taxAmount) }}</span>
          <strong class="scm-num">含税合计 {{ currency(grandTotal) }}</strong>
        </div>

        <label class="scm-field" style="margin-top: 12px;">
          <span class="scm-field-label">备注</span>
          <textarea v-model="form.remark" class="scm-textarea" placeholder="交付、质保或价格说明" />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">保存后状态为草稿；冻结/黑名单供应商不可下单。</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button class="scm-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '保存中…' : '保存采购订单' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
