<script setup>
import { reactive, ref } from 'vue'
import { DEPRECIATION_METHODS, DEPRECIATION_METHOD_LABELS } from '../constants'
import { integer, percent } from '../format'

const props = defineProps({
  categories: { type: Array, default: () => [] },
  locations: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saveCategory: { type: Function, required: true },
  saveLocation: { type: Function, required: true }
})

const emit = defineEmits(['saved', 'retry'])

const dialog = reactive({ open: false, type: 'category', mode: 'create', id: '' })
const form = reactive({
  code: '',
  name: '',
  method: 'STRAIGHT_LINE',
  usefulLifeMonths: 60,
  residualRate: 0.05,
  address: ''
})
const saving = ref(false)
const formError = ref('')

function openCategory(item = null) {
  dialog.open = true
  dialog.type = 'category'
  dialog.mode = item ? 'edit' : 'create'
  dialog.id = item?.id || ''
  Object.assign(form, {
    code: item?.code || '',
    name: item?.name || '',
    method: item?.method || 'STRAIGHT_LINE',
    usefulLifeMonths: item?.usefulLifeMonths || 60,
    residualRate: item?.residualRate ?? 0.05,
    address: ''
  })
  formError.value = ''
}

function openLocation(item = null) {
  dialog.open = true
  dialog.type = 'location'
  dialog.mode = item ? 'edit' : 'create'
  dialog.id = item?.id || ''
  Object.assign(form, {
    code: item?.code || '',
    name: item?.name || '',
    address: item?.address || '',
    method: 'STRAIGHT_LINE',
    usefulLifeMonths: 60,
    residualRate: 0.05
  })
  formError.value = ''
}

async function submit() {
  if (!form.code.trim()) {
    formError.value = '请填写编码'
    return
  }
  if (!form.name.trim()) {
    formError.value = '请填写名称'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const payload =
      dialog.type === 'category'
        ? {
            code: form.code.trim(),
            name: form.name.trim(),
            method: form.method,
            usefulLifeMonths: Number(form.usefulLifeMonths),
            residualRate: Number(form.residualRate)
          }
        : {
            code: form.code.trim(),
            name: form.name.trim(),
            address: form.address
          }
    const saved =
      dialog.type === 'category'
        ? await props.saveCategory(dialog.id, payload)
        : await props.saveLocation(dialog.id, payload)
    dialog.open = false
    emit('saved', { type: dialog.type, mode: dialog.mode, item: saved })
  } catch (e) {
    formError.value = e.message || '保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div v-if="error" class="eam-inline-note" style="margin-bottom: 14px; background: #fbe9e5; border-color: #eccac2; color: #a63f2f;">
    <span aria-hidden="true">◆</span>
    <span>{{ error }}，请检查网关或切换数据模式后重试。</span>
    <button class="eam-link" type="button" style="color: #a63f2f;" @click="emit('retry')">重试</button>
  </div>

  <div v-if="loading" class="eam-summary-line">
    <span>正在加载分类与地点…</span>
  </div>

  <div class="eam-master-grid">
    <section class="eam-card eam-master-card">
      <header class="eam-card-head">
        <h2>资产分类</h2>
        <div style="display: flex; align-items: center; gap: 10px;">
          <span class="eam-head-note">{{ categories.length }} 个分类</span>
          <button v-if="canWrite" class="eam-btn small primary" type="button" @click="openCategory()">
            新增分类
          </button>
        </div>
      </header>
      <div class="eam-card-body">
        <table class="eam-mini-table" aria-label="资产分类">
          <thead>
            <tr>
              <th style="width: 92px;">编码</th>
              <th>分类名称</th>
              <th style="width: 92px;">折旧方法</th>
              <th style="width: 68px; text-align: right;">年限</th>
              <th style="width: 66px; text-align: right;">残值率</th>
              <th style="width: 58px; text-align: right;">资产</th>
              <th style="width: 56px;"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in categories" :key="item.id">
              <td class="eam-cell-no">{{ item.code }}</td>
              <td>
                <div class="eam-cell-main">
                  <strong>{{ item.name }}</strong>
                </div>
              </td>
              <td>{{ DEPRECIATION_METHOD_LABELS[item.method] || item.method }}</td>
              <td class="eam-num" style="text-align: right;">{{ integer(item.usefulLifeMonths) }} 月</td>
              <td class="eam-num" style="text-align: right;">{{ percent(item.residualRate) }}</td>
              <td class="eam-num" style="text-align: right;">{{ integer(item.assetCount) }}</td>
              <td style="text-align: right;">
                <button v-if="canWrite" class="eam-link" type="button" @click="openCategory(item)">编辑</button>
              </td>
            </tr>
            <tr v-if="!categories.length">
              <td colspan="7" class="eam-muted" style="text-align: center; padding: 20px;">暂无分类</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section class="eam-card eam-master-card">
      <header class="eam-card-head">
        <h2>存放地点</h2>
        <div style="display: flex; align-items: center; gap: 10px;">
          <span class="eam-head-note">{{ locations.length }} 个地点</span>
          <button v-if="canWrite" class="eam-btn small primary" type="button" @click="openLocation()">
            新增地点
          </button>
        </div>
      </header>
      <div class="eam-card-body">
        <table class="eam-mini-table" aria-label="存放地点">
          <thead>
            <tr>
              <th style="width: 116px;">编码</th>
              <th>地点名称</th>
              <th style="width: 58px; text-align: right;">资产</th>
              <th style="width: 56px;"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in locations" :key="item.id">
              <td class="eam-cell-no">{{ item.code }}</td>
              <td>
                <div class="eam-cell-main">
                  <strong>{{ item.name }}</strong>
                  <span class="eam-cell-sub">{{ item.address || '—' }}</span>
                </div>
              </td>
              <td class="eam-num" style="text-align: right;">{{ integer(item.assetCount) }}</td>
              <td style="text-align: right;">
                <button v-if="canWrite" class="eam-link" type="button" @click="openLocation(item)">编辑</button>
              </td>
            </tr>
            <tr v-if="!locations.length">
              <td colspan="4" class="eam-muted" style="text-align: center; padding: 20px;">暂无地点</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>

  <div v-if="!canWrite" class="eam-inline-note" style="margin-top: 14px;">
    <span aria-hidden="true">◆</span>
    <span>当前角色缺少 eam:asset:write 权限，分类与地点仅可查看。</span>
  </div>

  <div
    v-if="dialog.open"
    class="eam-overlay"
    role="dialog"
    aria-modal="true"
    :aria-label="`${dialog.mode === 'create' ? '新增' : '编辑'}${dialog.type === 'category' ? '资产分类' : '存放地点'}`"
    @click.self="dialog.open = false"
  >
    <div class="eam-dialog">
      <header class="eam-dialog-head">
        <div>
          <h2>{{ dialog.mode === 'create' ? '新增' : '编辑' }}{{ dialog.type === 'category' ? '资产分类' : '存放地点' }}</h2>
          <p>
            {{ dialog.type === 'category' ? '分类折旧政策影响新购置资产的月折旧额' : '地点用于资产存放与盘点范围划分' }}
          </p>
        </div>
        <button class="eam-dialog-close" type="button" aria-label="关闭" @click="dialog.open = false">×</button>
      </header>

      <div class="eam-dialog-body">
        <p v-if="formError" class="eam-dialog-error" role="alert">{{ formError }}</p>

        <div class="eam-form-grid">
          <label class="eam-field">
            <span class="eam-field-label eam-required">编码</span>
            <input v-model="form.code" class="eam-input" type="text" placeholder="如 EAM-IT" />
          </label>
          <label class="eam-field">
            <span class="eam-field-label eam-required">名称</span>
            <input v-model="form.name" class="eam-input" type="text" placeholder="名称" />
          </label>

          <template v-if="dialog.type === 'category'">
            <label class="eam-field span-2">
              <span class="eam-field-label">折旧方法</span>
              <select v-model="form.method" class="eam-select">
                <option v-for="item in DEPRECIATION_METHODS" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
            </label>
            <label class="eam-field">
              <span class="eam-field-label">折旧年限（月）</span>
              <input v-model="form.usefulLifeMonths" class="eam-input" type="number" min="1" step="1" />
            </label>
            <label class="eam-field">
              <span class="eam-field-label">预计净残值率</span>
              <input v-model="form.residualRate" class="eam-input" type="number" min="0" max="1" step="0.01" />
              <span class="eam-form-hint">0.05 表示 5%</span>
            </label>
          </template>

          <template v-else>
            <label class="eam-field span-2">
              <span class="eam-field-label">详细地址</span>
              <input v-model="form.address" class="eam-input" type="text" placeholder="省市区与门牌号" />
            </label>
          </template>
        </div>
      </div>

      <footer class="eam-dialog-foot">
        <span class="eam-form-hint">保存后立即生效，并同步资产卡片展示名称</span>
        <div style="display: flex; gap: 8px;">
          <button class="eam-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="eam-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
