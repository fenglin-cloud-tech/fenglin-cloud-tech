<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { INVENTORY_TASK_RESULTS } from '../constants'

const props = defineProps({
  mode: { type: String, default: 'check' },
  plan: { type: Object, default: null },
  task: { type: Object, required: true },
  categories: { type: Array, default: () => [] },
  locations: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const isCheck = computed(() => props.mode === 'check')
const isSurplus = computed(() => props.mode === 'surplus' || props.task.result === 'SURPLUS')
const isLoss = computed(() => props.task.result === 'MISSING')
const dialogTitle = computed(() =>
  isCheck.value ? '录入盘点结果' : isSurplus.value ? '登记盘盈' : '处理盘点差异'
)

const form = reactive({
  // FOUND 账实相符 / MISSING 盘亏，与后端 InventoryResult 枚举一致
  result: props.task.result === 'PENDING' ? 'FOUND' : props.task.result,
  actualLocationId:
    props.task.actualLocationId || props.task.expectedLocationId || props.locations[0]?.id || '',
  name: '',
  spec: '',
  originalValue: 5000,
  categoryId: props.task.categoryId || props.categories[0]?.id || '',
  remark: ''
})

const saving = ref(false)
const error = ref('')

const resultOptions = computed(() =>
  INVENTORY_TASK_RESULTS.filter(item => item.value !== 'PENDING' && item.value !== 'SURPLUS')
)

async function submit() {
  if (isCheck.value && !form.result) {
    error.value = '请选择盘点结果'
    return
  }
  if (isSurplus.value) {
    if (!form.name.trim()) {
      error.value = '请填写盘盈资产名称'
      return
    }
    if (!(Number(form.originalValue) > 0)) {
      error.value = '请填写盘盈资产重置原值'
      return
    }
  }
  if (!isCheck.value && !form.remark.trim()) {
    error.value = '请填写差异处理说明'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const payload = isCheck.value
      ? {
          result: form.result,
          actualLocationId: form.actualLocationId || null,
          remark: form.remark
        }
      : isSurplus.value
        ? {
            surplusName: form.name.trim(),
            surplusSpec: form.spec,
            surplusCategoryId: form.categoryId || null,
            surplusOriginalCost: Number(form.originalValue),
            actualLocationId: form.actualLocationId || null,
            remark: form.remark
          }
        : {
            // 盘亏只能核销（CONFIRM_LOSS），盘盈只能入账（CONFIRM_GAIN）
            action: form.result === 'MISSING' ? 'CONFIRM_LOSS' : 'CONFIRM_GAIN',
            remark: form.remark
          }
    const updated = await props.submitHandler(payload)
    emit('submitted', updated)
  } catch (e) {
    error.value = e.message || '盘点提交失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div
    class="eam-overlay"
    role="dialog"
    aria-modal="true"
    :aria-label="dialogTitle"
    @click.self="emit('close')"
  >
    <div class="eam-dialog">
      <header class="eam-dialog-head">
        <div>
          <h2>{{ dialogTitle }}</h2>
          <p>
            <template v-if="isCheck">实盘结果将更新任务状态，盘亏需在差异处理中核销。</template>
            <template v-else-if="isSurplus">账外实物资产登记为盘盈任务，差异处理时入账。</template>
            <template v-else>差异处理会同步调整资产台账与变更时间线。</template>
          </p>
        </div>
        <button class="eam-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="eam-dialog-body">
        <p v-if="error" class="eam-dialog-error" role="alert">{{ error }}</p>

        <div class="eam-dialog-summary">
          <div>
            <span>资产编号</span>
            <strong class="eam-num">{{ task.assetNo || '—' }}</strong>
          </div>
          <div>
            <span>资产名称</span>
            <strong>{{ task.name || '—' }}</strong>
          </div>
          <div>
            <span>当前结果</span>
            <strong><StatusBadge :value="task.result" kind="task" /></strong>
          </div>
          <div>
            <span>台账地点</span>
            <strong>{{ task.expectedLocationName || '—' }}</strong>
          </div>
          <div>
            <span>实盘地点</span>
            <strong>{{ task.actualLocationName || '—' }}</strong>
          </div>
          <div>
            <span>使用部门</span>
            <strong>{{ task.departmentName || '—' }}</strong>
          </div>
        </div>

        <template v-if="isCheck">
          <div class="eam-field">
            <span class="eam-field-label eam-required">盘点结果</span>
            <div style="display: flex; gap: 8px; flex-wrap: wrap; margin-top: 2px;">
              <button
                v-for="option in resultOptions"
                :key="option.value"
                class="eam-btn small"
                :class="{ primary: form.result === option.value }"
                type="button"
                @click="form.result = option.value"
              >
                {{ option.label }}
              </button>
            </div>
          </div>

          <div class="eam-form-grid" style="margin-top: 14px;">
            <label class="eam-field span-2">
              <span class="eam-field-label">实盘地点</span>
              <select v-model="form.actualLocationId" class="eam-select">
                <option v-for="item in locations" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field span-2">
              <span class="eam-field-label">盘点说明</span>
              <textarea v-model="form.remark" class="eam-textarea" placeholder="盘点方式、实物状态或差异线索"></textarea>
            </label>
          </div>

          <div class="eam-inline-note" style="margin-top: 14px;">
            <span aria-hidden="true">◆</span>
            <span>「账实相符」直接完成；「盘亏」需在差异处理中按盘亏核销。</span>
          </div>
        </template>

        <template v-else-if="isSurplus">
          <div class="eam-form-grid">
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">盘盈资产名称</span>
              <input v-model="form.name" class="eam-input" type="text" placeholder="账外资产名称" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label eam-required">重置原值（元）</span>
              <input v-model="form.originalValue" class="eam-input" type="number" min="0" step="0.01" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label">规格型号</span>
              <input v-model="form.spec" class="eam-input" type="text" placeholder="选填" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label">资产分类</span>
              <select v-model="form.categoryId" class="eam-select">
                <option v-for="item in categories" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">发现地点</span>
              <select v-model="form.actualLocationId" class="eam-select">
                <option v-for="item in locations" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field span-2">
              <span class="eam-field-label">登记说明</span>
              <textarea v-model="form.remark" class="eam-textarea" placeholder="发现经过与实物状态"></textarea>
            </label>
          </div>
        </template>

        <template v-else>
          <div
            v-if="isLoss"
            class="eam-inline-note"
            style="margin-bottom: 14px; background: #fbe9e5; border-color: #eccac2; color: #a63f2f;"
          >
            <span aria-hidden="true">◆</span>
            <span>确认盘亏后资产状态将调整为「盘亏待处置」，需在资产卡片中继续完成报废处置。</span>
          </div>
          <div v-else class="eam-inline-note" style="margin-bottom: 14px;">
            <span aria-hidden="true">◆</span>
            <span>盘盈资产将按登记的名称与原值补录至台账，并写入变更时间线。</span>
          </div>

          <div class="eam-form-grid">
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">差异处理说明</span>
              <textarea v-model="form.remark" class="eam-textarea" placeholder="说明差异原因、审批依据与后续动作"></textarea>
            </label>
          </div>
        </template>
      </div>

      <footer class="eam-dialog-foot">
        <span class="eam-form-hint">盘点计划：{{ plan?.code || '—' }}</span>
        <div style="display: flex; gap: 8px;">
          <button class="eam-btn" type="button" @click="emit('close')">取消</button>
          <button class="eam-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '提交中…' : isCheck ? '保存盘点结果' : isSurplus ? '登记盘盈' : '确认处理' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
