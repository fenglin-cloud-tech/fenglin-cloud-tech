<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { EMPLOYEE_STATUS_MAP } from '../constants'
import { amount, currency, dateTime, maskAccount } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({ keyword: '', department: '', status: '' }) },
  departments: { type: Array, default: () => [] },
  canWrite: { type: Boolean, default: false },
  summary: { type: Object, default: null },
  saveHandler: { type: Function, default: null }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'retry', 'saved'])

const draft = reactive({
  keyword: props.filters.keyword || '',
  department: props.filters.department || '',
  status: props.filters.status || ''
})

const selectedId = ref(props.items[0]?.id || '')
const selected = computed(() => props.items.find(item => item.id === selectedId.value) || props.items[0] || null)
const pages = computed(() => Math.max(1, Math.ceil(props.total / props.size)))

const dialog = reactive({ open: false, saving: false, error: '' })
const form = reactive({
  id: '', baseSalary: 0, postAllowance: 0, performancePay: 0, allowance: 0,
  socialBase: 0, housingFundBase: 0, otherDeduction: 0,
  bankName: '', bankAccount: '', effectiveDate: '', status: 'ACTIVE'
})

function statusOf(item) {
  return EMPLOYEE_STATUS_MAP[item.status] || EMPLOYEE_STATUS_MAP.ACTIVE
}

function submitSearch() {
  emit('search', { ...draft })
}

function reset() {
  draft.keyword = ''
  draft.department = ''
  draft.status = ''
  emit('reset')
}

function select(item) {
  selectedId.value = item.id
}

function openEdit(item) {
  if (!item) {
    return
  }
  Object.assign(form, {
    id: item.id,
    baseSalary: item.baseSalary,
    postAllowance: item.postAllowance,
    performancePay: item.performancePay,
    allowance: item.allowance,
    socialBase: item.socialBase,
    housingFundBase: item.housingFundBase,
    otherDeduction: item.otherDeduction,
    bankName: item.bankName,
    bankAccount: item.bankAccount,
    effectiveDate: item.effectiveDate,
    status: item.status
  })
  dialog.open = true
  dialog.error = ''
}

async function save() {
  if (!props.saveHandler) {
    return
  }
  dialog.saving = true
  dialog.error = ''
  try {
    const updated = await props.saveHandler(form.id, { ...form })
    dialog.open = false
    emit('saved', updated)
  } catch (e) {
    dialog.error = e.message || '薪资档案保存失败'
  } finally {
    dialog.saving = false
  }
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载员工薪资档案…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="薪资档案加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="pay-toolbar">
      <div class="pay-filters">
        <label class="pay-field">
          <span class="pay-field-label">关键词</span>
          <input
            v-model="draft.keyword"
            class="pay-input"
            type="search"
            placeholder="姓名 / 工号 / 岗位"
            @keyup.enter="submitSearch"
          />
        </label>
        <label class="pay-field">
          <span class="pay-field-label">部门</span>
          <select v-model="draft.department" class="pay-select">
            <option value="">全部部门</option>
            <option v-for="dept in departments" :key="dept.id" :value="dept.id">{{ dept.name }}</option>
          </select>
        </label>
        <label class="pay-field">
          <span class="pay-field-label">员工状态</span>
          <select v-model="draft.status" class="pay-select">
            <option value="">全部状态</option>
            <option value="ACTIVE">生效</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
        <button class="pay-btn primary" type="button" @click="submitSearch">查询</button>
        <button class="pay-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="pay-toolbar-right">
        <span class="pay-muted">在册 {{ total }} 人 · 本期应发 {{ currency(summary?.gross) }}</span>
      </div>
    </section>

    <StatusState
      v-if="!items.length"
      state="empty"
      title="没有匹配的薪资档案"
      description="调整部门或关键词后重试，或先在人力·组织人事中完成员工入职。"
    >
      <template #action>
        <button class="pay-btn" type="button" @click="reset">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="pay-profile-layout">
      <div>
        <div class="pay-table-wrap">
          <table class="pay-table">
            <thead>
              <tr>
                <th>员工</th>
                <th>部门 / 岗位</th>
                <th class="pay-cell-amount">基本工资</th>
                <th class="pay-cell-amount">津贴</th>
                <th class="pay-cell-amount">绩效</th>
                <th class="pay-cell-amount">社保基数</th>
                <th>状态</th>
                <th class="pay-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in items"
                :key="item.id"
                class="is-clickable"
                :class="{ 'is-selected': selected && selected.id === item.id }"
                @click="select(item)"
              >
                <td>
                  <div class="pay-cell-main">
                    <strong>{{ item.name }}</strong>
                    <span class="pay-cell-sub pay-num">{{ item.employeeNo }}</span>
                  </div>
                </td>
                <td>
                  <div class="pay-cell-main">
                    <span>{{ item.department }}</span>
                    <span class="pay-cell-sub">{{ item.position }} · {{ item.level }}</span>
                  </div>
                </td>
                <td class="pay-cell-amount pay-num">{{ amount(item.baseSalary) }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.postAllowance) }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.performancePay) }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.socialBase) }}</td>
                <td><StatusBadge :label="statusOf(item).label" :tone="statusOf(item).tone" /></td>
                <td class="pay-actions-cell">
                  <button class="pay-link" type="button" @click.stop="select(item)">详情</button>
                  <button
                    v-if="canWrite"
                    class="pay-link"
                    type="button"
                    style="margin-left: 10px;"
                    @click.stop="openEdit(item)"
                  >
                    编辑
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="pay-pager">
          <span>第 {{ page }} / {{ pages }} 页 · 共 {{ total }} 条</span>
          <div class="pay-pager-btns">
            <button class="pay-page-btn" type="button" :disabled="page <= 1" @click="emit('page-change', page - 1)">上一页</button>
            <button class="pay-page-btn active" type="button">{{ page }}</button>
            <button class="pay-page-btn" type="button" :disabled="page >= pages" @click="emit('page-change', page + 1)">下一页</button>
          </div>
        </div>
      </div>

      <aside v-if="selected" class="pay-card pay-profile-side">
        <header class="pay-card-head">
          <h2>{{ selected.name }} · 薪资档案</h2>
          <StatusBadge :label="statusOf(selected).label" :tone="statusOf(selected).tone" />
        </header>
        <div class="pay-card-body">
          <div class="pay-profile-id">
            <span class="pay-profile-avatar" aria-hidden="true">{{ selected.name.charAt(0) }}</span>
            <div>
              <strong>{{ selected.name }}</strong>
              <p class="pay-muted">{{ selected.employeeNo }} · {{ selected.position }}</p>
              <p class="pay-muted">{{ selected.department }} · {{ selected.level }}</p>
            </div>
          </div>

          <div class="pay-value-panel">
            <div class="pay-value-cell">
              <span>月度应发</span>
              <strong>{{ currency(selected.baseSalary + selected.postAllowance + selected.performancePay + selected.allowance) }}</strong>
            </div>
            <div class="pay-value-cell">
              <span>社保基数</span>
              <strong>{{ amount(selected.socialBase) }}</strong>
            </div>
            <div class="pay-value-cell">
              <span>公积金基数</span>
              <strong>{{ amount(selected.housingFundBase) }}</strong>
            </div>
          </div>

          <dl class="pay-kv">
            <div><dt>基本工资</dt><dd class="pay-num">{{ currency(selected.baseSalary) }}</dd></div>
            <div><dt>岗位津贴</dt><dd class="pay-num">{{ currency(selected.postAllowance) }}</dd></div>
            <div><dt>绩效标准</dt><dd class="pay-num">{{ currency(selected.performancePay) }}</dd></div>
            <div><dt>综合补贴</dt><dd class="pay-num">{{ currency(selected.allowance) }}</dd></div>
            <div><dt>专项附加扣除</dt><dd class="pay-muted">由「专项附加扣除」台账按月维护</dd></div>
            <div><dt>生效日期</dt><dd>{{ selected.effectiveDate || '—' }}</dd></div>
            <div><dt>开户行</dt><dd>{{ selected.bankName || '—' }}</dd></div>
            <div><dt>工资卡</dt><dd class="pay-num">{{ maskAccount(selected.bankAccount) }}</dd></div>
            <div><dt>入职日期</dt><dd>{{ selected.joinedAt || '—' }}</dd></div>
            <div><dt>联系电话</dt><dd>{{ selected.phone || '—' }}</dd></div>
          </dl>

          <p class="pay-muted" style="font-size: 11px; margin-top: 10px;">
            档案更新于 {{ dateTime(selected.effectiveDate) }}，调整薪资将同步影响本期试算与累计个税。
          </p>
          <button v-if="canWrite" class="pay-btn primary" type="button" style="margin-top: 12px;" @click="openEdit(selected)">
            编辑薪资档案
          </button>
        </div>
      </aside>
    </div>

    <div v-if="dialog.open" class="pay-overlay" @click.self="dialog.open = false">
      <div class="pay-dialog" role="dialog" aria-modal="true" aria-label="编辑薪资档案">
        <header class="pay-dialog-head">
          <div>
            <h2>编辑薪资档案</h2>
            <p>调整固定薪资、社保基数与银行卡信息，保存后立即参与本期试算。</p>
          </div>
          <button class="pay-dialog-close" type="button" @click="dialog.open = false">×</button>
        </header>
        <div class="pay-dialog-body">
          <div v-if="dialog.error" class="pay-dialog-error">{{ dialog.error }}</div>
          <div class="pay-form-grid">
            <label class="pay-field">
              <span class="pay-field-label">基本工资（元）</span>
              <input v-model.number="form.baseSalary" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">岗位津贴（元）</span>
              <input v-model.number="form.postAllowance" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">绩效标准（元）</span>
              <input v-model.number="form.performancePay" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">综合补贴（元）</span>
              <input v-model.number="form.allowance" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">社保基数（元）</span>
              <input v-model.number="form.socialBase" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">公积金基数（元）</span>
              <input v-model.number="form.housingFundBase" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">其他扣款（元）</span>
              <input v-model.number="form.otherDeduction" class="pay-input" type="number" min="0" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">生效日期</span>
              <input v-model="form.effectiveDate" class="pay-input" type="date" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">开户行</span>
              <input v-model="form.bankName" class="pay-input" type="text" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">工资卡号</span>
              <input v-model="form.bankAccount" class="pay-input" type="text" />
            </label>
            <label class="pay-field">
              <span class="pay-field-label">员工状态</span>
              <select v-model="form.status" class="pay-select">
                <option value="ACTIVE">生效</option>
                <option value="DISABLED">停用</option>
              </select>
            </label>
          </div>
        </div>
        <footer class="pay-dialog-foot">
          <span class="pay-muted" style="font-size: 11px;">薪资档案变更将写入审计日志</span>
          <div style="display: flex; gap: 8px;">
            <button class="pay-btn" type="button" @click="dialog.open = false">取消</button>
            <button class="pay-btn primary" type="button" :disabled="dialog.saving" @click="save">
              {{ dialog.saving ? '保存中…' : '保存档案' }}
            </button>
          </div>
        </footer>
      </div>
    </div>
  </template>
</template>
