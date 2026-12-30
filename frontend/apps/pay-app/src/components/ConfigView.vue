<script setup>
import { reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { SALARY_ITEM_CATEGORIES, SALARY_ITEM_TYPE_LABELS } from '../constants'
import { amount, percent } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  social: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saveItemHandler: { type: Function, default: null },
  createItemHandler: { type: Function, default: null },
  saveSocialHandler: { type: Function, default: null }
})

const emit = defineEmits(['retry', 'saved'])

const active = ref('items')
const dialog = reactive({ open: false, saving: false, error: '', mode: 'edit' })
const form = reactive({ id: '', code: '', name: '', type: 'EARNING', category: 'OTHER', taxable: true, affectsSocialBase: false, defaultAmount: 0, enabled: true, sort: 100 })
const socialForm = reactive({ region: '', effectiveFrom: '', socialBaseMin: 0, socialBaseMax: 0, fundBaseMin: 0, fundBaseMax: 0, fundRatio: 0, medicalFixed: 0, account: '', rates: [] })
const socialSaving = ref(false)
const socialError = ref('')
const socialNotice = ref('')

watch(
  () => props.social,
  value => {
    if (!value) {
      return
    }
    Object.assign(socialForm, {
      region: value.region,
      effectiveFrom: value.effectiveFrom,
      socialBaseMin: value.socialBaseMin,
      socialBaseMax: value.socialBaseMax,
      fundBaseMin: value.fundBaseMin,
      fundBaseMax: value.fundBaseMax,
      fundRatio: value.fundRatio,
      medicalFixed: value.medicalFixed,
      account: value.account,
      rates: (value.rates || []).map(item => ({ ...item }))
    })
  },
  { immediate: true }
)

function openCreate() {
  Object.assign(form, {
    id: '', code: '', name: '', type: 'EARNING', category: 'OTHER', taxable: true,
    affectsSocialBase: false, defaultAmount: 0, enabled: true, sort: 100
  })
  dialog.mode = 'create'
  dialog.error = ''
  dialog.open = true
}

function openEdit(item) {
  Object.assign(form, {
    id: item.id,
    code: item.code,
    name: item.name,
    type: item.type,
    category: item.category || 'OTHER',
    taxable: item.taxable,
    affectsSocialBase: item.affectsSocialBase,
    defaultAmount: item.defaultAmount,
    enabled: item.enabled,
    sort: item.sort
  })
  dialog.mode = 'edit'
  dialog.error = ''
  dialog.open = true
}

async function submitItem() {
  dialog.saving = true
  dialog.error = ''
  try {
    const handler = dialog.mode === 'create' ? props.createItemHandler : props.saveItemHandler
    if (!handler) {
      return
    }
    const payload = { ...form }
    const saved = dialog.mode === 'create'
      ? await handler(payload)
      : await handler(form.id, payload)
    dialog.open = false
    emit('saved', saved)
  } catch (e) {
    dialog.error = e.message || '薪资项目保存失败'
  } finally {
    dialog.saving = false
  }
}

async function saveSocial() {
  if (!props.saveSocialHandler) {
    return
  }
  socialSaving.value = true
  socialError.value = ''
  socialNotice.value = ''
  try {
    const saved = await props.saveSocialHandler({
      ...socialForm,
      rates: socialForm.rates.map(item => ({ ...item }))
    })
    socialNotice.value = `社保公积金配置已保存（${saved.region}，${saved.effectiveFrom} 生效）`
    emit('saved', saved)
  } catch (e) {
    socialError.value = e.message || '社保公积金配置保存失败'
  } finally {
    socialSaving.value = false
  }
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载薪资项目与社保配置…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="薪资配置加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <div class="pay-subtabs" role="tablist">
      <button class="pay-subtab" :class="{ active: active === 'items' }" type="button" @click="active = 'items'">
        薪资项目
        <span class="pay-subtab-count">{{ items.length }}</span>
      </button>
      <button class="pay-subtab" :class="{ active: active === 'social' }" type="button" @click="active = 'social'">
        社保公积金配置
      </button>
      <span class="pay-muted pay-subtabs-note">配置变更仅影响未锁定期间，已锁定批次保留原口径</span>
    </div>

    <template v-if="active === 'items'">
      <section class="pay-card">
        <header class="pay-card-head">
          <h2>薪资项目</h2>
          <div style="display: flex; align-items: center; gap: 10px;">
            <span class="pay-head-note">收入项与扣款项按排序参与算薪</span>
            <button v-if="canWrite" class="pay-btn small primary" type="button" @click="openCreate">新增项目</button>
          </div>
        </header>
        <div class="pay-table-wrap" style="border: 0;">
          <table class="pay-table">
            <thead>
              <tr>
                <th>排序</th>
                <th>项目</th>
                <th>类型</th>
                <th>计税</th>
                <th>项目分类</th>
                <th class="pay-cell-amount">默认金额</th>
                <th>状态</th>
                <th v-if="canWrite" class="pay-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id">
                <td class="pay-num">{{ item.sort }}</td>
                <td>
                  <div class="pay-cell-main">
                    <strong>{{ item.name }}</strong>
                    <span class="pay-cell-sub pay-num">{{ item.code }}</span>
                  </div>
                </td>
                <td><StatusBadge :label="SALARY_ITEM_TYPE_LABELS[item.type] || item.type" :tone="item.type === 'DEDUCTION' ? 'danger' : 'ok'" /></td>
                <td>{{ item.taxable ? '计税' : '不计税' }}</td>
                <td class="pay-muted">{{ item.categoryLabel }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.defaultAmount) }}</td>
                <td><StatusBadge :label="item.enabled ? '启用' : '停用'" :tone="item.enabled ? 'ok' : 'gray'" /></td>
                <td v-if="canWrite" class="pay-actions-cell">
                  <button class="pay-link" type="button" @click="openEdit(item)">编辑</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <template v-else>
      <div v-if="social" class="pay-social-layout">
        <section class="pay-card">
          <header class="pay-card-head">
            <h2>缴费基数与规则</h2>
            <StatusBadge :label="`${social.region} · ${social.effectiveFrom} 生效`" tone="info" />
          </header>
          <div class="pay-card-body">
            <div class="pay-form-grid">
              <label class="pay-field">
                <span class="pay-field-label">参保地区</span>
                <input v-model="socialForm.region" class="pay-input" type="text" :disabled="!canWrite" />
              </label>
              <label class="pay-field">
                <span class="pay-field-label">生效日期</span>
                <input v-model="socialForm.effectiveFrom" class="pay-input" type="date" :disabled="!canWrite" />
              </label>
              <label class="pay-field">
                <span class="pay-field-label">社保基数下限（元）</span>
                <input v-model.number="socialForm.socialBaseMin" class="pay-input" type="number" :disabled="!canWrite" />
              </label>
              <label class="pay-field">
                <span class="pay-field-label">社保基数上限（元）</span>
                <input v-model.number="socialForm.socialBaseMax" class="pay-input" type="number" :disabled="!canWrite" />
              </label>
              <label class="pay-field">
                <span class="pay-field-label">公积金基数下限（元）</span>
                <input v-model.number="socialForm.fundBaseMin" class="pay-input" type="number" :disabled="!canWrite" />
              </label>
              <label class="pay-field">
                <span class="pay-field-label">公积金基数上限（元）</span>
                <input v-model.number="socialForm.fundBaseMax" class="pay-input" type="number" :disabled="!canWrite" />
              </label>
              <label class="pay-field">
                <span class="pay-field-label">公积金比例</span>
                <input v-model.number="socialForm.fundRatio" class="pay-input" type="number" step="0.01" min="0" max="1" :disabled="!canWrite" />
                <span class="pay-form-hint">{{ percent(socialForm.fundRatio, 0) }}</span>
              </label>
              <label class="pay-field">
                <span class="pay-field-label">大额医疗固定额（元）</span>
                <input v-model.number="socialForm.medicalFixed" class="pay-input" type="number" min="0" :disabled="!canWrite" />
              </label>
              <label class="pay-field span-2">
                <span class="pay-field-label">经办机构</span>
                <input v-model="socialForm.account" class="pay-input" type="text" :disabled="!canWrite" />
              </label>
            </div>
            <p v-if="socialError" class="pay-dialog-error" style="margin-top: 12px;">{{ socialError }}</p>
            <p v-if="socialNotice" class="pay-inline-note" style="margin-top: 12px;">{{ socialNotice }}</p>
            <button v-if="canWrite" class="pay-btn primary" type="button" style="margin-top: 12px;" :disabled="socialSaving" @click="saveSocial">
              {{ socialSaving ? '保存中…' : '保存社保配置' }}
            </button>
          </div>
        </section>

        <section class="pay-card">
          <header class="pay-card-head">
            <h2>险种费率</h2>
            <span class="pay-head-note">单位与个人比例</span>
          </header>
          <div class="pay-table-wrap" style="border: 0;">
            <table class="pay-table">
              <thead>
                <tr>
                  <th>险种</th>
                  <th class="pay-cell-amount">单位比例</th>
                  <th class="pay-cell-amount">个人比例</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(rate, index) in socialForm.rates" :key="rate.key">
                  <td>{{ rate.name }}</td>
                  <td class="pay-cell-amount">
                    <input v-model.number="rate.company" class="pay-input pay-input-mini" type="number" step="0.001" :disabled="!canWrite" />
                    <span class="pay-muted"> {{ percent(rate.company, 1) }}</span>
                  </td>
                  <td class="pay-cell-amount">
                    <input v-model.number="rate.personal" class="pay-input pay-input-mini" type="number" step="0.001" :disabled="!canWrite" />
                    <span class="pay-muted"> {{ percent(rate.personal, 1) }}</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="pay-card-body" style="border-top: 1px solid var(--pay-line-soft);">
            <p class="pay-muted" style="font-size: 11.5px;">
              社保个人合计 {{ percent(10.5, 1) }}，公积金个人 {{ percent(socialForm.fundRatio, 0) }}；
              基数低于下限自动托底、高于上限自动封顶，个人与单位差额进入成本中心。
            </p>
          </div>
        </section>
      </div>
    </template>

    <div v-if="dialog.open" class="pay-overlay" @click.self="dialog.open = false">
      <div class="pay-dialog" role="dialog" aria-modal="true" aria-label="薪资项目">
        <header class="pay-dialog-head">
          <div>
            <h2>{{ dialog.mode === 'create' ? '新增薪资项目' : '编辑薪资项目' }}</h2>
            <p>项目编码与计算规则由薪酬专员维护，停用后不再参与后续算薪。</p>
          </div>
          <button class="pay-dialog-close" type="button" @click="dialog.open = false">×</button>
        </header>
        <div class="pay-dialog-body">
          <div v-if="dialog.error" class="pay-dialog-error">{{ dialog.error }}</div>
          <div class="pay-form-grid">
            <label class="pay-field">
              <span class="pay-field-label">项目编码</span>
              <input v-model="form.code" class="pay-input" type="text" placeholder="如 COMMISSION" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">项目名称</span>
              <input v-model="form.name" class="pay-input" type="text" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">类型</span>
              <select v-model="form.type" class="pay-select">
                <option value="EARNING">收入项</option>
                <option value="DEDUCTION">扣款项</option>
              </select>
            </label>
            <label class="pay-field">
              <span class="pay-field-label">是否计税</span>
              <select v-model="form.taxable" class="pay-select">
                <option :value="true">计税</option>
                <option :value="false">不计税</option>
              </select>
            </label>
            <label class="pay-field">
              <span class="pay-field-label">项目分类</span>
              <select v-model="form.category" class="pay-select">
                <option v-for="item in SALARY_ITEM_CATEGORIES" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
            </label>
            <label class="pay-field">
              <span class="pay-field-label">默认金额（元）</span>
              <input v-model.number="form.defaultAmount" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">状态</span>
              <select v-model="form.enabled" class="pay-select">
                <option :value="true">启用</option>
                <option :value="false">停用</option>
              </select>
            </label>
          </div>
        </div>
        <footer class="pay-dialog-foot">
          <span class="pay-muted" style="font-size: 11px;">当前合计 {{ items.length }} 个薪资项目</span>
          <div style="display: flex; gap: 8px;">
            <button class="pay-btn" type="button" @click="dialog.open = false">取消</button>
            <button class="pay-btn primary" type="button" :disabled="dialog.saving" @click="submitItem">
              {{ dialog.saving ? '保存中…' : '保存项目' }}
            </button>
          </div>
        </footer>
      </div>
    </div>
  </template>
</template>
