<script setup>
import { computed, reactive, ref } from 'vue'
import { addDays, currency, today } from '../../format'

const props = defineProps({
  materials: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true },
  prefill: { type: Object, default: null }
})

const emit = defineEmits(['close', 'submitted'])

function blankLine() {
  return { key: `line_${Date.now()}_${Math.random()}`, materialId: '', quantity: 1, estimatedPrice: 0 }
}

const form = reactive({
  department: props.prefill?.department || props.departments[0] || '',
  requester: props.prefill?.requester || '',
  priority: props.prefill?.priority || 'MEDIUM',
  needByDate: props.prefill?.needByDate || addDays(today(), 14),
  purpose: props.prefill?.purpose || '',
  comment: '',
  lines: [blankLine()]
})

const error = ref('')
const saving = ref(false)

const total = computed(() => form.lines.reduce((sum, line) =>
  sum + Number(line.quantity || 0) * Number(line.estimatedPrice || 0), 0))

function materialOf(id) {
  return props.materials.find(item => item.id === id)
}

function onMaterialChange(line) {
  const material = materialOf(line.materialId)
  if (material) {
    line.estimatedPrice = Number(material.standardCost || 0)
  }
}

function addLine() {
  form.lines.push(blankLine())
}

function removeLine(index) {
  if (form.lines.length === 1) {
    return
  }
  form.lines.splice(index, 1)
}

async function submit() {
  error.value = ''
  if (!form.department) {
    error.value = '请选择申请部门'
    return
  }
  if (!form.purpose.trim()) {
    error.value = '请填写请购用途'
    return
  }
  const validLines = form.lines.filter(line => line.materialId && Number(line.quantity) > 0)
  if (!validLines.length) {
    error.value = '请至少选择一项物料并填写数量'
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
          estimatedPrice: Number(line.estimatedPrice)
        }
      })
    })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '请购单保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建请购单">
    <div class="scm-dialog wide">
      <header class="scm-dialog-head">
        <div>
          <h2>新建请购单</h2>
          <p>请购保存为草稿，提交后进入采购审批；批准后可转为采购订单。</p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>

        <div class="scm-form-grid">
          <label class="scm-field">
            <span class="scm-field-label scm-required">申请部门</span>
            <select v-model="form.department" class="scm-select">
              <option v-for="item in departments" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">申请人</span>
            <input v-model="form.requester" class="scm-input" placeholder="默认当前用户" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">优先级</span>
            <select v-model="form.priority" class="scm-select">
              <option value="HIGH">高</option>
              <option value="MEDIUM">中</option>
              <option value="LOW">低</option>
            </select>
          </label>
          <label class="scm-field">
            <span class="scm-field-label">需求日期</span>
            <input v-model="form.needByDate" class="scm-input" type="date" />
          </label>
          <label class="scm-field span-2">
            <span class="scm-field-label scm-required">请购用途</span>
            <input v-model="form.purpose" class="scm-input" placeholder="如 Q1 产线扩产备料" />
          </label>
        </div>

        <div class="scm-form-section-title">
          请购明细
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
            <input v-model.number="line.quantity" class="scm-input" type="number" min="0" step="1" aria-label="数量" />
            <input v-model.number="line.estimatedPrice" class="scm-input" type="number" min="0" step="0.01" aria-label="估算单价" />
            <span class="scm-line-amount scm-num">{{ currency(Number(line.quantity || 0) * Number(line.estimatedPrice || 0)) }}</span>
            <button class="scm-btn small danger" type="button" :disabled="form.lines.length === 1" @click="removeLine(index)">删除</button>
          </div>
        </div>
        <div class="scm-line-total">
          <span>请购预算合计</span>
          <strong class="scm-num">{{ currency(total) }}</strong>
        </div>

        <label class="scm-field" style="margin-top: 12px;">
          <span class="scm-field-label">说明</span>
          <textarea v-model="form.comment" class="scm-textarea" placeholder="补充交期、替代料或预算说明" />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">共 {{ form.lines.length }} 行明细 · 保存后状态为草稿</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button class="scm-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '保存中…' : '保存请购单' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
