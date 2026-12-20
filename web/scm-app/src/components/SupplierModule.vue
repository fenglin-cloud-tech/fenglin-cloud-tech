<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import SupplierListView from './supplier/SupplierListView.vue'
import SupplierDetail from './supplier/SupplierDetail.vue'
import SupplierFormDialog from './supplier/SupplierFormDialog.vue'
import SupplierReviewDialog from './supplier/SupplierReviewDialog.vue'
import SupplierEvaluationDialog from './supplier/SupplierEvaluationDialog.vue'
import SupplierBlockDialog from './supplier/SupplierBlockDialog.vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import Pager from './Pager.vue'
import PermissionNote from './PermissionNote.vue'
import { SCM_PERMISSIONS } from '../constants'
import { missingPermissionNotes } from '../permissions'
import { dateText } from '../format'

const props = defineProps({
  sub: { type: String, default: 'list' },
  meta: { type: Object, default: () => ({ buyers: [] }) }
})

const emit = defineEmits(['sub-change', 'title-change'])

const ctx = inject('scm')
const client = ctx.client
const permissionSet = computed(() => ctx.permissionSet.value)

const filters = reactive({
  keyword: '',
  status: 'ALL',
  level: 'ALL'
})

const list = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  summary: null
})

const detail = reactive({ id: '', data: null, loading: false, error: '' })

const reviewQueue = reactive({ items: [], total: 0, page: 1, size: 10, loading: false, error: '' })

const performance = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  level: 'ALL',
  keyword: '',
  activeSuppliers: [],
  selectedSupplierId: ''
})

const dialogs = reactive({
  form: { open: false, supplier: null },
  review: { open: false, supplier: null },
  evaluate: { open: false, supplier: null },
  block: { open: false, supplier: null, mode: 'freeze' }
})

const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  SCM_PERMISSIONS.SUPPLIER_WRITE,
  SCM_PERMISSIONS.SUPPLIER_REVIEW,
  SCM_PERMISSIONS.SUPPLIER_EVALUATE,
  SCM_PERMISSIONS.SUPPLIER_BLOCK
]))

async function loadList(page = list.page) {
  list.loading = true
  list.error = ''
  try {
    const data = await client.value.suppliers({ ...filters, page, size: list.size })
    list.items = data.items || []
    list.total = data.total || 0
    list.page = data.page || page
    list.summary = data.summary || null
  } catch (e) {
    list.error = e.message || '供应商列表加载失败'
  } finally {
    list.loading = false
  }
}

async function loadDetail(id) {
  detail.id = id
  detail.loading = true
  detail.error = ''
  try {
    detail.data = await client.value.supplier(id)
  } catch (e) {
    detail.data = null
    detail.error = e.message || '供应商详情加载失败'
  } finally {
    detail.loading = false
  }
}

async function loadReviewQueue(page = reviewQueue.page) {
  reviewQueue.loading = true
  reviewQueue.error = ''
  try {
    const data = await client.value.suppliers({ status: 'PENDING_REVIEW', page, size: reviewQueue.size })
    reviewQueue.items = data.items || []
    reviewQueue.total = data.total || 0
    reviewQueue.page = data.page || page
  } catch (e) {
    reviewQueue.error = e.message || '准入审核队列加载失败'
  } finally {
    reviewQueue.loading = false
  }
}

async function loadPerformance(page = performance.page) {
  performance.loading = true
  performance.error = ''
  try {
    const [data, suppliers] = await Promise.all([
      client.value.evaluations({
        level: performance.level,
        keyword: performance.keyword,
        page,
        size: performance.size
      }),
      client.value.suppliers({ status: 'ACTIVE', page: 1, size: 50 })
    ])
    performance.items = data.items || []
    performance.total = data.total || 0
    performance.page = data.page || page
    performance.activeSuppliers = suppliers.items || []
    performance.selectedSupplierId = performance.selectedSupplierId || performance.activeSuppliers[0]?.id || ''
  } catch (e) {
    performance.error = e.message || '绩效评估加载失败'
  } finally {
    performance.loading = false
  }
}

function refresh() {
  if (detail.id) {
    loadDetail(detail.id)
    return
  }
  if (props.sub === 'review') {
    loadReviewQueue(1)
  } else if (props.sub === 'performance') {
    loadPerformance(1)
  } else {
    loadList(1)
  }
}

function search(nextFilters) {
  Object.assign(filters, nextFilters)
  loadList(1)
}

function resetFilters() {
  filters.keyword = ''
  filters.status = 'ALL'
  filters.level = 'ALL'
  loadList(1)
}

function openDetail(id) {
  loadDetail(id)
}

function closeDetail() {
  detail.id = ''
  detail.data = null
  detail.error = ''
  refresh()
}

function openCreate() {
  dialogs.form.supplier = null
  dialogs.form.open = true
}

function openEdit() {
  dialogs.form.supplier = detail.data
  dialogs.form.open = true
}

async function resolveSupplier(item) {
  const target = item?.id ? item : detail.data
  if (!target) {
    return null
  }
  if (Array.isArray(target.qualifications) && target.performance) {
    return target
  }
  try {
    return await client.value.supplier(target.id)
  } catch {
    return target
  }
}

async function openReview(item) {
  const target = await resolveSupplier(item)
  if (!target) {
    return
  }
  dialogs.review.supplier = target
  dialogs.review.open = true
}

async function openEvaluate(item) {
  const target = await resolveSupplier(item)
  if (!target) {
    return
  }
  dialogs.evaluate.supplier = target
  dialogs.evaluate.open = true
}

function openBlock(mode, item) {
  dialogs.block.supplier = item || detail.data
  dialogs.block.mode = mode
  dialogs.block.open = true
}

function submitSupplierPayload(payload) {
  if (dialogs.form.supplier?.id) {
    return client.value.updateSupplier(dialogs.form.supplier.id, payload)
  }
  return client.value.createSupplier(payload)
}

async function onFormSubmitted(saved) {
  dialogs.form.open = false
  ctx.showToast(`供应商「${saved?.name || ''}」已保存为草稿`)
  await loadList(1)
  if (saved?.id) {
    loadDetail(saved.id)
  }
}

async function submitForReview(item) {
  try {
    await client.value.submitSupplier(item.id)
    ctx.showToast(`「${item.name}」已提交准入审核`)
    await loadList(list.page)
    if (detail.id === item.id) {
      loadDetail(item.id)
    }
  } catch (e) {
    ctx.showToast(e.message || '提交准入审核失败')
  }
}

async function onReviewed() {
  dialogs.review.open = false
  ctx.showToast('准入审核结果已保存')
  await loadList(list.page)
  await loadReviewQueue(1)
  if (detail.id) {
    loadDetail(detail.id)
  }
  if (props.sub === 'performance') {
    loadPerformance(1)
  }
}

async function onEvaluated() {
  dialogs.evaluate.open = false
  ctx.showToast('绩效评估已提交，供应商等级已同步更新')
  await loadPerformance(performance.page)
  await loadList(list.page)
  if (detail.id) {
    loadDetail(detail.id)
  }
}

async function onBlocked() {
  dialogs.block.open = false
  ctx.showToast(dialogs.block.mode === 'blacklist' ? '供应商已加入黑名单' : '供应商已冻结')
  await loadList(list.page)
  if (detail.id) {
    loadDetail(detail.id)
  }
}

async function unfreeze(item) {
  try {
    await client.value.unfreezeSupplier(item.id)
    ctx.showToast(`「${item.name}」已解除冻结`)
    await loadList(list.page)
    if (detail.id) {
      loadDetail(detail.id)
    }
  } catch (e) {
    ctx.showToast(e.message || '解除冻结失败')
  }
}

function evaluateSelected() {
  const supplier = performance.activeSuppliers.find(item => item.id === performance.selectedSupplierId)
  if (!supplier) {
    ctx.showToast('请选择需要评估的合格供应商')
    return
  }
  openEvaluate(supplier)
}

function openFromEvaluation(evaluation) {
  const supplier = performance.activeSuppliers.find(item => item.id === evaluation.supplierId)
  if (supplier) {
    openEvaluate(supplier)
    return
  }
  loadDetail(evaluation.supplierId)
}

watch(() => props.sub, value => {
  if (detail.id) {
    return
  }
  if (value === 'review') {
    loadReviewQueue(1)
  } else if (value === 'performance') {
    loadPerformance(1)
  } else {
    loadList(list.page)
  }
})

onMounted(() => {
  if (props.sub === 'review') {
    loadReviewQueue(1)
  } else if (props.sub === 'performance') {
    loadPerformance(1)
  } else {
    loadList(1)
  }
})

defineExpose({ loadList, loadReviewQueue, loadPerformance })
</script>

<template>
  <section class="scm-module">
    <SupplierDetail
      v-if="detail.id"
      :supplier="detail.data"
      :loading="detail.loading"
      :error="detail.error"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @back="closeDetail"
      @retry="loadDetail(detail.id)"
      @submit="submitForReview(detail.data || {})"
      @review="openReview(detail.data)"
      @freeze="openBlock('freeze')"
      @unfreeze="unfreeze(detail.data || {})"
      @blacklist="openBlock('blacklist')"
      @evaluate="openEvaluate(detail.data)"
      @edit="openEdit"
    />

    <SupplierListView
      v-else-if="sub === 'list'"
      :items="list.items"
      :total="list.total"
      :page="list.page"
      :size="list.size"
      :loading="list.loading"
      :error="list.error"
      :filters="filters"
      :summary="list.summary"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="search"
      @reset="resetFilters"
      @page-change="page => loadList(page)"
      @size-change="size => { list.size = size; loadList(1) }"
      @view="openDetail"
      @create="openCreate"
      @submit="submitForReview"
      @review="openReview"
      @retry="loadList(list.page)"
    />

    <template v-else-if="sub === 'review'">
      <div class="scm-section-head">
        <div>
          <h2>供应商准入审核队列</h2>
          <p class="scm-muted">核验资质有效期、现场审核结论与付款条件，通过后纳入合格供方名录。</p>
        </div>
        <button class="scm-btn" type="button" @click="loadReviewQueue(1)">刷新队列</button>
      </div>

      <PermissionNote
        :notes="permissionSet.has('scm:supplier:approve') ? [] : [{ permission: 'scm:supplier:approve', label: '供应商准入审核' }]"
        title="无准入审核权限"
        description="审核按钮已禁用，请联系租户管理员授予："
      />

      <StatusState v-if="reviewQueue.loading" state="loading" title="正在加载准入审核队列…" />
      <StatusState
        v-else-if="reviewQueue.error"
        state="error"
        title="准入审核队列加载失败"
        :description="reviewQueue.error"
        @retry="loadReviewQueue(1)"
      />
      <StatusState
        v-else-if="!reviewQueue.items.length"
        state="empty"
        title="暂无待准入审核的供应商"
        description="新增供应商提交准入后将出现在此处。"
      />
      <template v-else>
        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>供应商</th>
                <th>分类 / 等级</th>
                <th>提交时间</th>
                <th>资质</th>
                <th class="scm-cell-amount">年度采购额</th>
                <th>采购员</th>
                <th class="scm-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in reviewQueue.items" :key="item.id">
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ item.name }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ item.code }}</span>
                  </div>
                </td>
                <td>
                  <div class="scm-cell-inline">
                    <StatusBadge kind="category" :value="item.category" />
                    <StatusBadge kind="grade" :value="item.grade" />
                  </div>
                </td>
                <td>{{ item.updatedAt ? dateText(item.updatedAt) : '—' }}</td>
                <td>
                  <span :class="item.pendingQualifications ? 'scm-warn-text' : 'scm-ok-text'">
                    {{ item.pendingQualifications ? `${item.pendingQualifications} 项待补正` : '材料齐全' }}
                  </span>
                </td>
                <td class="scm-cell-amount scm-num">{{ Number(item.amountYtd || 0).toLocaleString('zh-CN') }}</td>
                <td>{{ item.buyer || '—' }}</td>
                <td class="scm-actions-cell">
                  <button class="scm-btn small" type="button" @click="openDetail(item.id)">查看档案</button>
                  <button
                    class="scm-btn small primary"
                    type="button"
                    :disabled="!permissionSet.has('scm:supplier:approve')"
                    :title="permissionSet.has('scm:supplier:approve') ? '' : '缺少权限 scm:supplier:approve'"
                    @click="openReview(item)"
                  >
                    办理审核
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="reviewQueue.total"
          :page="reviewQueue.page"
          :size="reviewQueue.size"
          @change="loadReviewQueue"
          @size-change="size => { reviewQueue.size = size; loadReviewQueue(1) }"
        />
      </template>
    </template>

    <template v-else>
      <div class="scm-section-head">
        <div>
          <h2>供应商绩效评估</h2>
          <p class="scm-muted">季度评分与评级，评分结果回写供应商等级，作为份额分配与整改依据。</p>
        </div>
        <div class="scm-toolbar-right">
          <select v-model="performance.selectedSupplierId" class="scm-select" aria-label="选择评估供应商">
            <option value="">选择合格供应商</option>
            <option v-for="item in performance.activeSuppliers" :key="item.id" :value="item.id">
              {{ item.name }}（{{ item.code }}）
            </option>
          </select>
          <button
            class="scm-btn primary"
            type="button"
            :disabled="!permissionSet.has('scm:supplier:write')"
            :title="permissionSet.has('scm:supplier:write') ? '' : '缺少权限 scm:supplier:write'"
            @click="evaluateSelected"
          >
            发起绩效评估
          </button>
        </div>
      </div>

      <PermissionNote
        :notes="permissionSet.has('scm:supplier:write') ? [] : [{ permission: 'scm:supplier:write', label: '供应商绩效评估' }]"
        title="无绩效评估权限"
        description="评分入口已禁用，请联系租户管理员授予："
      />

      <div class="scm-toolbar">
        <div class="scm-filters">
          <label class="scm-field">
            <span class="scm-field-label">供应商 / 周期</span>
            <input v-model="performance.keyword" class="scm-input" type="search" placeholder="名称、周期或评估人" @keyup.enter="loadPerformance(1)" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">评级</span>
            <select v-model="performance.level" class="scm-select">
              <option value="ALL">全部评级</option>
              <option value="A">A 级</option>
              <option value="B">B 级</option>
              <option value="C">C 级</option>
              <option value="D">D 级</option>
            </select>
          </label>
          <button class="scm-btn" type="button" @click="loadPerformance(1)">查询</button>
        </div>
        <span class="scm-muted" style="font-size: 11px;">权重：交付 30% · 质量 30% · 价格 20% · 服务 20%</span>
      </div>

      <StatusState v-if="performance.loading" state="loading" title="正在加载绩效评估…" />
      <StatusState
        v-else-if="performance.error"
        state="error"
        title="绩效评估加载失败"
        :description="performance.error"
        @retry="loadPerformance(performance.page)"
      />
      <StatusState
        v-else-if="!performance.items.length"
        state="empty"
        title="暂无绩效评估记录"
        description="选择合格供应商发起评估，或调整评级筛选。"
      />
      <template v-else>
        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>供应商</th>
                <th>评估周期</th>
                <th class="scm-cell-amount">质量</th>
                <th class="scm-cell-amount">交付</th>
                <th class="scm-cell-amount">价格</th>
                <th class="scm-cell-amount">服务</th>
                <th class="scm-cell-amount">加权总分</th>
                <th>评级</th>
                <th>评估人</th>
                <th class="scm-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in performance.items" :key="item.id">
                <td><strong>{{ item.supplierName }}</strong></td>
                <td>{{ item.period }}</td>
                <td class="scm-cell-amount scm-num">{{ item.quality }}</td>
                <td class="scm-cell-amount scm-num">{{ item.delivery }}</td>
                <td class="scm-cell-amount scm-num">{{ item.price }}</td>
                <td class="scm-cell-amount scm-num">{{ item.service }}</td>
                <td class="scm-cell-amount"><strong class="scm-num">{{ Number(item.score).toFixed(1) }}</strong></td>
                <td><StatusBadge kind="level" :value="item.level" /></td>
                <td>{{ item.evaluator }}<span class="scm-cell-sub">{{ dateText(item.evaluatedAt) }}</span></td>
                <td class="scm-actions-cell">
                  <button class="scm-btn small" type="button" @click="openDetail(item.supplierId)">查看档案</button>
                  <button
                    class="scm-btn small"
                    type="button"
                    :disabled="!permissionSet.has('scm:supplier:write')"
                    :title="permissionSet.has('scm:supplier:write') ? '' : '缺少权限 scm:supplier:write'"
                    @click="openFromEvaluation(item)"
                  >
                    再次评估
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="performance.total"
          :page="performance.page"
          :size="performance.size"
          @change="loadPerformance"
          @size-change="size => { performance.size = size; loadPerformance(1) }"
        />
        <p class="scm-list-foot scm-muted">
          当前合格供应商 {{ performance.activeSuppliers.length }} 家 · 评分低于 70 分将触发整改流程并降为 D 级。
        </p>
      </template>
    </template>

    <SupplierFormDialog
      v-if="dialogs.form.open"
      :supplier="dialogs.form.supplier"
      :buyers="meta.buyers || []"
      :submit-handler="submitSupplierPayload"
      @close="dialogs.form.open = false"
      @submitted="onFormSubmitted"
    />

    <SupplierReviewDialog
      v-if="dialogs.review.open && dialogs.review.supplier"
      :supplier="dialogs.review.supplier"
      :submit-handler="body => client.reviewSupplier(dialogs.review.supplier.id, body)"
      @close="dialogs.review.open = false"
      @submitted="onReviewed"
    />

    <SupplierEvaluationDialog
      v-if="dialogs.evaluate.open && dialogs.evaluate.supplier"
      :supplier="dialogs.evaluate.supplier"
      :submit-handler="body => client.evaluateSupplier(dialogs.evaluate.supplier.id, body)"
      @close="dialogs.evaluate.open = false"
      @submitted="onEvaluated"
    />

    <SupplierBlockDialog
      v-if="dialogs.block.open && dialogs.block.supplier"
      :supplier="dialogs.block.supplier"
      :mode="dialogs.block.mode"
      :submit-handler="body => dialogs.block.mode === 'blacklist'
        ? client.blacklistSupplier(dialogs.block.supplier.id, body)
        : client.freezeSupplier(dialogs.block.supplier.id, body)"
      @close="dialogs.block.open = false"
      @submitted="onBlocked"
    />
  </section>
</template>
