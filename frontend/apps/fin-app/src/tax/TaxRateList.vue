<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { taxRateActionState } from './actions'
import {
  TAX_RATE_CATEGORIES,
  TAX_RATE_KINDS,
  rateText,
  taxRateCategoryMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ keyword: '', category: 'ALL', status: 'ALL' })
const modal = ref({ open: false, mode: 'create', id: '', saving: false, error: '' })
const form = ref({ code: '', name: '', category: 'VAT', kind: 'STANDARD', rate: 13, effectiveFrom: '2026-12-18', status: 'ACTIVE', remark: '' })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)

function can(permission) {
  return permission === 'fin:tax:write' ? props.canWrite : false
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.taxRates(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '税率税码加载失败' }
  }
}

function search() {
  filters.value.keyword = filters.value.keyword.trim()
  load()
}

function reset() {
  filters.value = { keyword: '', category: 'ALL', status: 'ALL' }
  load()
}

function openCreate() {
  form.value = { code: '', name: '', category: 'VAT', kind: 'STANDARD', rate: 13, effectiveFrom: '2026-12-18', status: 'ACTIVE', remark: '' }
  modal.value = { open: true, mode: 'create', id: '', saving: false, error: '' }
}

function openEdit(rate) {
  const state = taxRateActionState(rate, { can }).edit
  if (!state.visible) {
    return
  }
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  form.value = {
    code: rate.code,
    name: rate.name,
    category: rate.category,
    kind: rate.kind,
    rate: Number((rate.rate * 100).toFixed(4)),
    effectiveFrom: rate.effectiveFrom,
    status: rate.status,
    remark: rate.remark
  }
  modal.value = { open: true, mode: 'edit', id: rate.id, saving: false, error: '' }
}

async function save() {
  modal.value = { ...modal.value, saving: true, error: '' }
  try {
    const payload = {
      ...form.value,
      rate: (Number(form.value.rate) || 0) / 100
    }
    if (modal.value.mode === 'create') {
      await props.client.createTaxRate(payload)
      showToast(`税码 ${payload.code} 已创建`)
    } else {
      await props.client.updateTaxRate(modal.value.id, payload)
      showToast(`税码 ${payload.code} 已更新`)
    }
    modal.value = { ...modal.value, open: false, saving: false }
    await load()
    emit('changed', '')
  } catch (e) {
    modal.value = { ...modal.value, saving: false, error: e.message || '税码保存失败' }
  }
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="税码 / 名称 / 备注" aria-label="搜索税率税码" @keyup.enter="search" />
        </label>
        <label class="fin-field">
          <span>税种类别</span>
          <select v-model="filters.category" aria-label="按税种类别筛选">
            <option value="ALL">全部类别</option>
            <option v-for="item in TAX_RATE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按税码状态筛选">
            <option value="ALL">全部状态</option>
            <option value="ACTIVE">启用</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">共 <b>{{ list.total }}</b> 个税码 · 启用 <b>{{ list.summary.active || 0 }}</b> 个</div>
        <button class="fin-btn primary" type="button" :disabled="!canWrite" :title="canWrite ? '' : '缺少 fin:tax:write 权限'" @click="openCreate">
          新增税码
        </button>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">新增与编辑税码已禁用：缺少 <code>fin:tax:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载税率税码…" />
      <StatusState v-else-if="list.error" state="error" title="税率税码加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的税码"
        description="调整筛选条件，或新增一个税码。"
      >
        <template #action>
          <button class="fin-btn" type="button" :disabled="!canWrite" @click="openCreate">新增税码</button>
        </template>
      </StatusState>

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>税码</th>
              <th>名称</th>
              <th>类别</th>
              <th>计税方式</th>
              <th class="right">税率</th>
              <th>生效日期</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.code }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.system ? '系统预置' : '自定义' }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.name }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.remark }}</span>
              </td>
              <td><StatusBadge :label="taxRateCategoryMeta(item.category).label" :tone="taxRateCategoryMeta(item.category).tone" /></td>
              <td>{{ (TAX_RATE_KINDS.find(kind => kind.value === item.kind) || {}).label || item.kind }}</td>
              <td class="right fin-num">{{ rateText(item.rate) }}</td>
              <td>{{ item.effectiveFrom }}</td>
              <td>
                <StatusBadge :label="item.status === 'ACTIVE' ? '启用' : '停用'" :tone="item.status === 'ACTIVE' ? 'ok' : 'gray'" />
              </td>
              <td class="right">
                <button
                  v-if="taxRateActionState(item, { can }).edit.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!taxRateActionState(item, { can }).edit.allowed"
                  :title="taxRateActionState(item, { can }).edit.reason"
                  @click="openEdit(item)"
                >
                  编辑
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="modal.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="税率税码表单">
        <div class="fin-modal-head">
          <div>
            <h3>{{ modal.mode === 'create' ? '新增税率税码' : '编辑税率税码' }}</h3>
            <p class="fin-modal-sub fin-muted">税码用于发票开具与申报表取数，系统预置税码不可修改。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="modal.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>税码编码</span>
              <input v-model="form.code" type="text" :disabled="modal.mode === 'edit'" placeholder="如 VAT13" />
            </label>
            <label class="fin-field">
              <span>名称</span>
              <input v-model="form.name" type="text" placeholder="如 增值税 13%" />
            </label>
            <label class="fin-field">
              <span>税种类别</span>
              <select v-model="form.category">
                <option v-for="item in TAX_RATE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>计税方式</span>
              <select v-model="form.kind">
                <option v-for="item in TAX_RATE_KINDS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>税率（%）</span>
              <input v-model.number="form.rate" type="number" min="0" max="100" step="0.0001" />
            </label>
            <label class="fin-field">
              <span>生效日期</span>
              <input v-model="form.effectiveFrom" type="date" />
            </label>
            <label v-if="modal.mode === 'edit'" class="fin-field">
              <span>状态</span>
              <select v-model="form.status">
                <option value="ACTIVE">启用</option>
                <option value="DISABLED">停用</option>
              </select>
            </label>
            <label class="fin-field fin-field-wide">
              <span>备注</span>
              <input v-model="form.remark" type="text" placeholder="适用业务说明" />
            </label>
          </div>
          <p v-if="modal.error" class="fin-form-error">{{ modal.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="modal.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="modal.saving" @click="save">
            {{ modal.saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
