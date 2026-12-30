<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import {
  ACCOUNT_CATEGORIES,
  AUXILIARY_TYPES,
  BALANCE_DIRECTIONS,
  accountCategoryMeta,
  auxiliaryLabels,
  directionLabel
} from '../constants'
import { amountCell, money } from '../format'

const props = defineProps({
  tree: { type: Array, default: () => [] },
  items: { type: Array, default: () => [] },
  totals: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  period: { type: String, default: '' },
  filters: { type: Object, default: () => ({ keyword: '', category: 'ALL', direction: 'ALL', auxiliary: 'ALL' }) },
  canWrite: { type: Boolean, default: false },
  saveAccount: { type: Function, default: null },
  categories: { type: Array, default: () => ACCOUNT_CATEGORIES },
  directions: { type: Array, default: () => BALANCE_DIRECTIONS },
  auxiliaryTypes: { type: Array, default: () => AUXILIARY_TYPES }
})

const emit = defineEmits(['search', 'reset', 'retry', 'saved'])

const mode = ref('tree')
const keyword = ref(props.filters.keyword || '')
const form = reactive({
  category: props.filters.category || 'ALL',
  direction: props.filters.direction || 'ALL',
  auxiliary: props.filters.auxiliary || 'ALL'
})
const expanded = ref(new Set())
const selectedId = ref('')
const modal = reactive({
  open: false,
  mode: 'create',
  error: '',
  saving: false,
  form: {
    code: '',
    name: '',
    category: 'ASSET',
    direction: 'DEBIT',
    parentId: '',
    auxiliary: [],
    remark: ''
  }
})

watch(
  () => props.tree,
  roots => {
    const next = new Set(expanded.value)
    const walk = nodes => {
      nodes.forEach(node => {
        if (node.children?.length) {
          next.add(node.id)
          walk(node.children)
        }
      })
    }
    walk(roots || [])
    expanded.value = next
  },
  { immediate: true }
)

watch(
  () => props.filters,
  value => {
    if (!value) {
      return
    }
    keyword.value = value.keyword || ''
    form.category = value.category || 'ALL'
    form.direction = value.direction || 'ALL'
    form.auxiliary = value.auxiliary || 'ALL'
  },
  { deep: true }
)

const flatItems = computed(() => {
  if (props.items?.length) {
    return [...props.items].sort((a, b) => a.code.localeCompare(b.code))
  }
  const result = []
  const walk = (nodes, depth) => {
    ;(nodes || []).forEach(node => {
      result.push({ ...node, level: depth + 1 })
      walk(node.children, depth + 1)
    })
  }
  walk(props.tree, 0)
  return result.sort((a, b) => a.code.localeCompare(b.code))
})

/** 树形模式下按展开状态摊平，便于键盘与测试定位 */
const visibleRows = computed(() => {
  const rows = []
  const walk = (nodes, depth) => {
    ;(nodes || []).forEach(node => {
      rows.push({ node, depth })
      if (node.children?.length && expanded.value.has(node.id)) {
        walk(node.children, depth + 1)
      }
    })
  }
  walk(props.tree, 0)
  return rows
})

const selected = computed(() => flatItems.value.find(item => item.id === selectedId.value) || null)

const selectedChildren = computed(() => {
  if (!selected.value) {
    return []
  }
  return flatItems.value.filter(item => item.parentId === selected.value.id)
})

function toggle(id) {
  const next = new Set(expanded.value)
  if (next.has(id)) {
    next.delete(id)
  } else {
    next.add(id)
  }
  expanded.value = next
}

function submitSearch() {
  emit('search', {
    keyword: keyword.value.trim(),
    category: form.category,
    direction: form.direction,
    auxiliary: form.auxiliary
  })
}

function resetFilters() {
  keyword.value = ''
  form.category = 'ALL'
  form.direction = 'ALL'
  form.auxiliary = 'ALL'
  emit('reset')
}

function openCreate() {
  modal.mode = 'create'
  modal.error = ''
  modal.form = {
    code: '',
    name: '',
    category: 'ASSET',
    direction: 'DEBIT',
    parentId: '',
    auxiliary: [],
    remark: ''
  }
  modal.open = true
}

function openEdit(account) {
  if (!account) {
    return
  }
  modal.mode = 'edit'
  modal.error = ''
  modal.form = {
    id: account.id,
    code: account.code,
    name: account.name,
    category: account.category,
    direction: account.direction,
    parentId: account.parentId || '',
    auxiliary: [...(account.auxiliary || [])],
    remark: account.remark || ''
  }
  modal.open = true
}

function closeModal() {
  modal.open = false
  modal.error = ''
}

function toggleAuxiliary(value) {
  const list = modal.form.auxiliary || []
  modal.form.auxiliary = list.includes(value)
    ? list.filter(item => item !== value)
    : [...list, value]
}

async function submitModal() {
  const data = modal.form
  if (!data.name.trim()) {
    modal.error = '请填写科目名称'
    return
  }
  if (modal.mode === 'create' && !/^\d{4,8}$/.test(data.code.trim())) {
    modal.error = '科目编码需为 4-8 位数字'
    return
  }
  if (!props.saveAccount) {
    modal.error = '缺少保存接口'
    return
  }
  modal.saving = true
  modal.error = ''
  try {
    const result = await props.saveAccount(modal.mode === 'edit' ? data.id : '', {
      code: data.code.trim(),
      name: data.name.trim(),
      category: data.category,
      direction: data.direction,
      parentId: data.parentId || '',
      auxiliary: data.auxiliary || [],
      remark: data.remark || ''
    })
    modal.open = false
    emit('saved', { mode: modal.mode, item: result })
  } catch (e) {
    modal.error = e.message || '科目保存失败'
  } finally {
    modal.saving = false
  }
}

function parentOptions() {
  return flatItems.value.filter(item => !item.parentId && item.code !== modal.form.code)
}
</script>

<template>
  <section class="fin-accounts">
    <div class="fin-toolbar card">
      <div class="fin-filter-grid">
        <label class="fin-field">
          <span>科目搜索</span>
          <input
            v-model="keyword"
            type="search"
            aria-label="搜索科目"
            placeholder="输入科目编码或名称，如 1002 / 应收账款"
            @keyup.enter="submitSearch"
          />
        </label>
        <label class="fin-field">
          <span>科目类型</span>
          <select v-model="form.category" aria-label="科目类型筛选">
            <option value="ALL">全部类型</option>
            <option v-for="item in categories" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>余额方向</span>
          <select v-model="form.direction" aria-label="余额方向筛选">
            <option value="ALL">全部方向</option>
            <option v-for="item in directions" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>辅助核算</span>
          <select v-model="form.auxiliary" aria-label="辅助核算筛选">
            <option value="ALL">全部辅助</option>
            <option v-for="item in auxiliaryTypes" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="submitSearch">查询</button>
          <button class="fin-btn" type="button" @click="resetFilters">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-view-switch" role="group" aria-label="科目展示方式">
          <button
            class="fin-btn small"
            :class="{ 'is-on': mode === 'tree' }"
            type="button"
            @click="mode = 'tree'"
          >
            树形
          </button>
          <button
            class="fin-btn small"
            :class="{ 'is-on': mode === 'list' }"
            type="button"
            @click="mode = 'list'"
          >
            列表
          </button>
        </div>
        <div class="fin-actions">
          <span v-if="totals" class="fin-muted fin-account-total">
            科目 {{ totals.accountCount }} 个 · 明细 {{ totals.leafCount }} 个 · 借方余额
            <b class="fin-num">{{ money(totals.debitClosing) }}</b> · 贷方余额
            <b class="fin-num">{{ money(totals.creditClosing) }}</b>
          </span>
          <button v-if="canWrite" class="fin-btn primary small" type="button" @click="openCreate">新增科目</button>
        </div>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载科目表…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="科目表加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <div v-else-if="!flatItems.length" class="fin-card">
      <StatusState state="empty" title="没有符合条件的科目" description="调整科目类型、余额方向或辅助核算筛选后重试">
        <template #action>
          <button class="fin-btn" type="button" @click="resetFilters">清空筛选</button>
        </template>
      </StatusState>
    </div>

    <div v-else class="fin-account-layout">
      <div class="fin-card fin-account-main">
        <div v-if="mode === 'tree'" class="fin-tree">
          <div v-for="row in visibleRows" :key="row.node.id" class="fin-tree-block">
            <div
              class="fin-tree-row"
              :class="{ active: selectedId === row.node.id, 'is-parent': row.node.children?.length }"
              :style="{ paddingLeft: `${8 + row.depth * 18}px` }"
              role="button"
              tabindex="0"
              @click="selectedId = row.node.id"
              @keyup.enter="selectedId = row.node.id"
            >
              <button
                v-if="row.node.children?.length"
                class="fin-tree-toggle"
                type="button"
                :aria-label="expanded.has(row.node.id) ? '收起子科目' : '展开子科目'"
                @click.stop="toggle(row.node.id)"
              >
                {{ expanded.has(row.node.id) ? '−' : '+' }}
              </button>
              <span v-else class="fin-tree-dot" aria-hidden="true"></span>
              <span class="fin-code">{{ row.node.code }}</span>
              <span class="fin-tree-name">{{ row.node.name }}</span>
              <StatusBadge
                v-if="row.node.children?.length"
                label="汇总"
                tone="gray"
              />
              <StatusBadge
                v-if="(row.node.auxiliary || []).length"
                :label="`辅助 ${auxiliaryLabels(row.node.auxiliary).join('/')}`"
                tone="info"
                outline
              />
              <span class="fin-tree-amount fin-num" :title="`期末余额（${directionLabel(row.node.direction)}）`">
                {{ amountCell(row.node.closing) }}
              </span>
            </div>
          </div>
        </div>

        <div v-else class="fin-table-wrap">
          <table class="fin-table fin-account-table">
            <thead>
              <tr>
                <th>科目编码</th>
                <th>科目名称</th>
                <th>类型</th>
                <th>余额方向</th>
                <th>辅助核算</th>
                <th class="right">期初余额</th>
                <th class="right">本期借方</th>
                <th class="right">本期贷方</th>
                <th class="right">期末余额</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in flatItems"
                :key="item.id"
                :class="{ 'is-parent': item.children?.length, selected: selectedId === item.id }"
                @click="selectedId = item.id"
              >
                <td data-label="科目编码"><span class="fin-code">{{ item.code }}</span></td>
                <td data-label="科目名称">
                  <span :style="{ paddingLeft: `${(item.level - 1) * 12}px` }">{{ item.name }}</span>
                </td>
                <td data-label="类型">
                  <StatusBadge
                    :label="accountCategoryMeta(item.category).label"
                    :tone="accountCategoryMeta(item.category).tone"
                  />
                </td>
                <td data-label="余额方向">{{ directionLabel(item.direction) }}</td>
                <td data-label="辅助核算">
                  <span v-if="!(item.auxiliary || []).length" class="fin-muted">—</span>
                  <span v-else class="fin-tag-list">
                    <span v-for="aux in item.auxiliary" :key="aux" class="fin-tag">{{ auxiliaryLabels([aux])[0] }}</span>
                  </span>
                </td>
                <td data-label="期初余额" class="right fin-num">{{ amountCell(item.opening) }}</td>
                <td data-label="本期借方" class="right fin-num">{{ amountCell(item.debit) }}</td>
                <td data-label="本期贷方" class="right fin-num">{{ amountCell(item.credit) }}</td>
                <td data-label="期末余额" class="right fin-num fin-strong">{{ amountCell(item.closing) }}</td>
                <td data-label="状态">
                  <StatusBadge :label="item.status === 'DISABLED' ? '已停用' : '启用'" :tone="item.status === 'DISABLED' ? 'gray' : 'ok'" />
                </td>
                <td data-label="操作" class="right">
                  <button
                    v-if="canWrite"
                    class="fin-btn small ghost"
                    type="button"
                    @click.stop="openEdit(item)"
                  >
                    编辑
                  </button>
                  <span v-else class="fin-muted">只读</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <aside class="fin-card fin-account-side">
        <template v-if="selected">
          <div class="fin-card-head">
            <h3>{{ selected.name }}</h3>
            <span class="fin-code">{{ selected.code }}</span>
          </div>
          <div class="fin-tags">
            <StatusBadge
              :label="accountCategoryMeta(selected.category).label"
              :tone="accountCategoryMeta(selected.category).tone"
            />
            <StatusBadge :label="`余额方向 ${directionLabel(selected.direction)}`" tone="gray" outline />
            <StatusBadge :label="selected.status === 'DISABLED' ? '已停用' : '启用中'" :tone="selected.status === 'DISABLED' ? 'gray' : 'ok'" />
          </div>
          <dl class="fin-kv">
            <dt>期末余额</dt>
            <dd class="fin-num fin-strong">{{ money(selected.closing) }}</dd>
            <dt>期初余额</dt>
            <dd class="fin-num">{{ money(selected.opening) }}</dd>
            <dt>本期发生</dt>
            <dd class="fin-num">借 {{ money(selected.debit) }} / 贷 {{ money(selected.credit) }}</dd>
            <dt>辅助核算</dt>
            <dd>{{ (selected.auxiliary || []).length ? auxiliaryLabels(selected.auxiliary).join('、') : '未启用' }}</dd>
            <dt>科目说明</dt>
            <dd>{{ selected.remark || '—' }}</dd>
            <dt>下级科目</dt>
            <dd>{{ selectedChildren.length ? selectedChildren.map(item => item.name).join('、') : '无（明细科目）' }}</dd>
          </dl>
          <div class="fin-side-actions">
            <button v-if="canWrite" class="fin-btn small" type="button" @click="openEdit(selected)">编辑科目</button>
            <span class="fin-muted fin-side-tip">期间 {{ period || '—' }} · 数据来自总账科目余额</span>
          </div>
        </template>
        <div v-else class="fin-side-empty">
          <p class="fin-muted">选择左侧科目查看余额、辅助核算与科目说明</p>
          <p class="fin-muted fin-side-tip">科目表按类型与余额方向维护，明细科目方可录入凭证。</p>
        </div>
      </aside>
    </div>

    <div v-if="modal.open" class="fin-mask" @click.self="closeModal">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="会计科目维护">
        <div class="fin-modal-head">
          <div>
            <h3>{{ modal.mode === 'edit' ? '编辑会计科目' : '新增会计科目' }}</h3>
            <p class="fin-muted fin-modal-sub">科目编码一经使用不可修改；辅助核算影响凭证录入时的必填维度</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="closeModal">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>科目编码</span>
              <input
                v-model="modal.form.code"
                type="text"
                aria-label="科目编码"
                :disabled="modal.mode === 'edit'"
                placeholder="4-8 位数字，如 660201"
              />
            </label>
            <label class="fin-field">
              <span>科目名称</span>
              <input v-model="modal.form.name" type="text" aria-label="科目名称" placeholder="如 业务招待费" />
            </label>
            <label class="fin-field">
              <span>科目类型</span>
              <select v-model="modal.form.category" aria-label="科目类型">
                <option v-for="item in categories" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>余额方向</span>
              <select v-model="modal.form.direction" aria-label="余额方向">
                <option v-for="item in directions" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>上级科目</span>
              <select v-model="modal.form.parentId" aria-label="上级科目">
                <option value="">无（一级科目）</option>
                <option v-for="item in parentOptions()" :key="item.id" :value="item.id">
                  {{ item.code }} {{ item.name }}
                </option>
              </select>
            </label>
            <label class="fin-field">
              <span>科目说明</span>
              <input v-model="modal.form.remark" type="text" aria-label="科目说明" placeholder="选填" />
            </label>
          </div>
          <div class="fin-field fin-aux-field">
            <span>辅助核算</span>
            <div class="fin-check-group">
              <label v-for="item in auxiliaryTypes" :key="item.value" class="fin-checkbox">
                <input
                  type="checkbox"
                  :checked="(modal.form.auxiliary || []).includes(item.value)"
                  :value="item.value"
                  @change="toggleAuxiliary(item.value)"
                />
                <span>{{ item.label }}</span>
              </label>
            </div>
          </div>
          <p v-if="modal.error" class="fin-form-error" role="alert">{{ modal.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="closeModal">取消</button>
          <button class="fin-btn primary" type="button" :disabled="modal.saving" @click="submitModal">
            {{ modal.saving ? '保存中…' : '保存科目' }}
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
