<script setup>
import { reactive, ref } from 'vue'
import { currency, today } from '../format'

const props = defineProps({
  categories: { type: Array, default: () => [] },
  locations: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  name: '',
  categoryId: props.categories[0]?.id || '',
  departmentId: props.departments[0]?.id || '',
  locationId: props.locations[0]?.id || '',
  spec: '',
  brand: '',
  unit: '台',
  quantity: 1,
  originalValue: '',
  purchaseDate: today(),
  startDate: today(),
  supplier: '',
  keeperName: '',
  userName: '',
  userEmployeeNo: '',
  warrantyEnd: '',
  status: 'IN_USE',
  remark: ''
})

const saving = ref(false)
const error = ref('')

function validate() {
  if (!form.name.trim()) {
    return '请输入资产名称'
  }
  if (!form.categoryId) {
    return '请选择资产分类'
  }
  if (!form.departmentId) {
    return '请选择使用部门'
  }
  if (!form.locationId) {
    return '请选择存放地点'
  }
  const value = Number(form.originalValue)
  if (!Number.isFinite(value) || value <= 0) {
    return '请输入有效的购置原值'
  }
  if (!form.purchaseDate) {
    return '请选择购置日期'
  }
  return ''
}

async function submit() {
  const message = validate()
  if (message) {
    error.value = message
    return
  }
  saving.value = true
  error.value = ''
  try {
    const asset = await props.submitHandler({
      ...form,
      quantity: Number(form.quantity) || 1,
      originalValue: Number(form.originalValue)
    })
    emit('submitted', asset)
  } catch (e) {
    error.value = e.message || '购置登记提交失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="eam-overlay" role="dialog" aria-modal="true" aria-label="固定资产购置登记" @click.self="emit('close')">
    <div class="eam-dialog">
      <header class="eam-dialog-head">
        <div>
          <h2>固定资产购置登记</h2>
          <p>登记后自动生成资产编号并按分类折旧政策开始计提</p>
        </div>
        <button class="eam-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="eam-dialog-body">
        <p v-if="error" class="eam-dialog-error" role="alert">{{ error }}</p>

        <div class="eam-form-grid">
          <label class="eam-field span-2">
            <span class="eam-field-label eam-required">资产名称</span>
            <input v-model="form.name" class="eam-input" type="text" placeholder="如：研发图形工作站" />
          </label>

          <label class="eam-field">
            <span class="eam-field-label eam-required">资产分类</span>
            <select v-model="form.categoryId" class="eam-select">
              <option value="">请选择分类</option>
              <option v-for="item in categories" :key="item.id" :value="item.id">
                {{ item.name }}（{{ item.usefulLifeMonths }} 个月）
              </option>
            </select>
          </label>
          <label class="eam-field">
            <span class="eam-field-label eam-required">使用部门</span>
            <select v-model="form.departmentId" class="eam-select">
              <option value="">请选择部门</option>
              <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>

          <label class="eam-field span-2">
            <span class="eam-field-label eam-required">存放地点</span>
            <select v-model="form.locationId" class="eam-select">
              <option value="">请选择地点</option>
              <option v-for="item in locations" :key="item.id" :value="item.id">
                {{ item.name }}
              </option>
            </select>
          </label>

          <label class="eam-field">
            <span class="eam-field-label">规格型号</span>
            <input v-model="form.spec" class="eam-input" type="text" placeholder="CPU / 内存 / 尺寸等" />
          </label>
          <label class="eam-field">
            <span class="eam-field-label">品牌</span>
            <input v-model="form.brand" class="eam-input" type="text" placeholder="如：Dell" />
          </label>

          <label class="eam-field">
            <span class="eam-field-label eam-required">购置原值（元）</span>
            <input v-model="form.originalValue" class="eam-input" type="number" min="0" step="0.01" placeholder="0.00" />
            <span v-if="form.originalValue" class="eam-form-hint">{{ currency(form.originalValue) }}</span>
          </label>
          <div class="eam-field">
            <span class="eam-field-label">数量 / 单位</span>
            <div style="display: flex; gap: 8px;">
              <input v-model="form.quantity" class="eam-input" type="number" min="1" step="1" style="width: 90px;" />
              <input v-model="form.unit" class="eam-input" type="text" style="flex: 1;" placeholder="台 / 套 / 批" />
            </div>
          </div>

          <label class="eam-field">
            <span class="eam-field-label eam-required">购置日期</span>
            <input v-model="form.purchaseDate" class="eam-input" type="date" />
          </label>
          <label class="eam-field">
            <span class="eam-field-label">启用日期</span>
            <input v-model="form.startDate" class="eam-input" type="date" />
            <span class="eam-form-hint">登记参考，启用按月折旧起始于购置次月</span>
          </label>

          <label class="eam-field">
            <span class="eam-field-label">供应商</span>
            <input v-model="form.supplier" class="eam-input" type="text" placeholder="供应商全称" />
          </label>
          <label class="eam-field">
            <span class="eam-field-label">保修截止</span>
            <input v-model="form.warrantyEnd" class="eam-input" type="date" />
          </label>

          <label class="eam-field">
            <span class="eam-field-label">保管人</span>
            <input v-model="form.keeperName" class="eam-input" type="text" placeholder="资产保管责任人" />
          </label>
          <label class="eam-field">
            <span class="eam-field-label">使用人</span>
            <input v-model="form.userName" class="eam-input" type="text" placeholder="留空表示待领用" />
          </label>

          <label class="eam-field">
            <span class="eam-field-label">入账状态</span>
            <input class="eam-input" type="text" value="在库（购置入账）" disabled />
            <span class="eam-form-hint">购置入账固定为在库，领用后转为在用</span>
          </label>
          <label class="eam-field">
            <span class="eam-field-label">员工编号</span>
            <input v-model="form.userEmployeeNo" class="eam-input" type="text" placeholder="使用人员工编号" />
          </label>

          <label class="eam-field span-2">
            <span class="eam-field-label">备注</span>
            <textarea v-model="form.remark" class="eam-textarea" placeholder="采购背景、验收情况等"></textarea>
          </label>
        </div>

        <div class="eam-inline-note" style="margin-top: 14px;">
          <span aria-hidden="true">◆</span>
          <span>
            折旧年限与残值率沿用所选分类的政策；本期契约落库字段为名称、分类、规格、使用部门、存放地点、
            原值、购置日期、保管人与备注，品牌/数量/供应商/保修/启用日期待主数据与合同接口就绪后接入。
          </span>
        </div>
      </div>

      <footer class="eam-dialog-foot">
        <span class="eam-form-hint">提交后生成资产编号并写入变更时间线</span>
        <div style="display: flex; gap: 8px;">
          <button class="eam-btn" type="button" @click="emit('close')">取消</button>
          <button class="eam-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '提交中…' : '确认登记' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
