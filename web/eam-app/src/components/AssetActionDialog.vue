<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { ACTION_MAP } from '../constants'
import { currency, today } from '../format'

const props = defineProps({
  action: { type: String, required: true },
  asset: { type: Object, required: true },
  categories: { type: Array, default: () => [] },
  locations: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const config = computed(() => ACTION_MAP[props.action] || { label: '业务办理', description: '' })

const form = reactive({
  userName: props.asset.userName || '',
  userEmployeeNo: props.asset.userEmployeeNo || '',
  departmentId: props.asset.departmentId || props.departments[0]?.id || '',
  locationId: props.asset.locationId || props.locations[0]?.id || '',
  date: today(),
  borrowedBy: '',
  repairVendor: '',
  repairReason: '',
  scrapReason: '',
  scrapDate: today(),
  income: 0,
  remark: ''
})

const saving = ref(false)
const error = ref('')

function validate() {
  if (props.action === 'issue') {
    if (!form.userName.trim()) {
      return '请填写使用人'
    }
    if (!form.departmentId) {
      return '请选择使用部门'
    }
  }
  if (props.action === 'return' && !form.locationId) {
    return '请选择退库地点'
  }
  if (props.action === 'transfer') {
    if (!form.departmentId) {
      return '请选择调入部门'
    }
    if (!form.locationId) {
      return '请选择调入地点'
    }
  }
  if (props.action === 'borrow' && !form.borrowedBy.trim()) {
    return '请填写借用方'
  }
  if (props.action === 'repair') {
    if (!form.repairVendor.trim()) {
      return '请填写维修服务商'
    }
    if (!form.repairReason.trim()) {
      return '请填写维修原因'
    }
  }
  if (props.action === 'dispose' && !form.scrapReason.trim()) {
    return '请填写报废原因'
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
    const updated = await props.submitHandler(props.action, { ...form })
    emit('submitted', updated)
  } catch (e) {
    error.value = e.message || `${config.value.label}办理失败`
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="eam-overlay" role="dialog" aria-modal="true" :aria-label="`${config.label}办理`" @click.self="emit('close')">
    <div class="eam-dialog">
      <header class="eam-dialog-head">
        <div>
          <h2>{{ config.label }}办理</h2>
          <p>{{ config.description }}</p>
        </div>
        <button class="eam-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="eam-dialog-body">
        <p v-if="error" class="eam-dialog-error" role="alert">{{ error }}</p>

        <div class="eam-dialog-summary">
          <div>
            <span>资产编号</span>
            <strong class="eam-num">{{ asset.assetNo }}</strong>
          </div>
          <div>
            <span>资产名称</span>
            <strong>{{ asset.name }}</strong>
          </div>
          <div>
            <span>当前状态</span>
            <strong><StatusBadge :value="asset.status" /></strong>
          </div>
          <div>
            <span>使用部门</span>
            <strong>{{ asset.departmentName || '—' }}</strong>
          </div>
          <div>
            <span>存放地点</span>
            <strong>{{ asset.locationName || '—' }}</strong>
          </div>
          <div>
            <span>账面净值</span>
            <strong class="eam-num">{{ currency(asset.netValue) }}</strong>
          </div>
        </div>

        <div class="eam-form-grid">
          <template v-if="action === 'issue'">
            <label class="eam-field">
              <span class="eam-field-label eam-required">使用人</span>
              <input v-model="form.userName" class="eam-input" type="text" placeholder="员工姓名" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label eam-required">使用部门</span>
              <select v-model="form.departmentId" class="eam-select">
                <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">员工编号</span>
              <input v-model="form.userEmployeeNo" class="eam-input" type="text" placeholder="如 FL20210018（选填）" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label">使用地点</span>
              <select v-model="form.locationId" class="eam-select">
                <option v-for="item in locations" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">领用日期</span>
              <input v-model="form.date" class="eam-input" type="date" />
            </label>
          </template>

          <template v-else-if="action === 'return'">
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">退库地点</span>
              <select v-model="form.locationId" class="eam-select">
                <option v-for="item in locations" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">退库日期</span>
              <input v-model="form.date" class="eam-input" type="date" />
            </label>
            <div class="eam-field" style="justify-content: flex-end;">
              <span class="eam-form-hint">退库后资产转为「在库」，使用人信息清空。</span>
            </div>
          </template>

          <template v-else-if="action === 'transfer'">
            <label class="eam-field">
              <span class="eam-field-label eam-required">调入部门</span>
              <select v-model="form.departmentId" class="eam-select">
                <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label eam-required">调入地点</span>
              <select v-model="form.locationId" class="eam-select">
                <option v-for="item in locations" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">调拨日期</span>
              <input v-model="form.date" class="eam-input" type="date" />
            </label>
          </template>

          <template v-else-if="action === 'borrow'">
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">借用方</span>
              <input v-model="form.borrowedBy" class="eam-input" type="text" placeholder="借用部门、外部单位或个人" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label">借出日期</span>
              <input v-model="form.date" class="eam-input" type="date" />
            </label>
            <div class="eam-field" style="justify-content: flex-end;">
              <span class="eam-form-hint">借用归还后资产恢复在用或在库状态。</span>
            </div>
          </template>

          <template v-else-if="action === 'give-back'">
            <label class="eam-field">
              <span class="eam-field-label">归还日期</span>
              <input v-model="form.date" class="eam-input" type="date" />
            </label>
            <div class="eam-field span-2" style="justify-content: flex-end;">
              <span class="eam-form-hint">借用方：{{ asset.borrowedBy || '—' }}</span>
            </div>
          </template>

          <template v-else-if="action === 'repair'">
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">维修服务商</span>
              <input v-model="form.repairVendor" class="eam-input" type="text" placeholder="内部维修组或外部服务商" />
            </label>
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">维修原因</span>
              <textarea v-model="form.repairReason" class="eam-textarea" placeholder="故障现象、损坏部位与处理要求"></textarea>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">送修日期</span>
              <input v-model="form.date" class="eam-input" type="date" />
            </label>
          </template>

          <template v-else-if="action === 'dispose'">
            <label class="eam-field span-2">
              <span class="eam-field-label eam-required">报废原因</span>
              <textarea
                v-model="form.scrapReason"
                class="eam-textarea"
                placeholder="说明损坏情况、维修成本与净值比较等处置依据"
              ></textarea>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">处置日期</span>
              <input v-model="form.scrapDate" class="eam-input" type="date" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label">处置收入（元）</span>
              <input v-model="form.income" class="eam-input" type="number" min="0" step="0.01" />
            </label>
            <div class="eam-field span-2" style="justify-content: flex-end;">
              <span class="eam-form-hint">
                报废需具备 eam:asset:dispose 权限，提交后资产直接转为「已处置」并写入时间线。
              </span>
            </div>
          </template>

          <label class="eam-field span-2">
            <span class="eam-field-label">备注</span>
            <textarea v-model="form.remark" class="eam-textarea" placeholder="补充说明（选填）"></textarea>
          </label>
        </div>
      </div>

      <footer class="eam-dialog-foot">
        <span class="eam-form-hint">操作将写入资产变更时间线，可在资产卡片中追溯。</span>
        <div style="display: flex; gap: 8px;">
          <button class="eam-btn" type="button" @click="emit('close')">取消</button>
          <button
            class="eam-btn"
            :class="action === 'dispose' ? 'danger' : 'primary'"
            type="button"
            :disabled="saving"
            @click="submit"
          >
            {{ saving ? '提交中…' : `确认${config.label}` }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
