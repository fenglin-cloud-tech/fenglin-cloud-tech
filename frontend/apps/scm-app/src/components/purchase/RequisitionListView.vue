<script setup>
import { reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { REQUISITION_STATUSES, SCM_PERMISSIONS } from '../../constants'
import { amount, compactCurrency, currency, dateText } from '../../format'
import { purchaseActionStates } from '../../permissions'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  summary: { type: Object, default: null },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'search', 'reset', 'page-change', 'size-change', 'create', 'submit', 'approve', 'convert', 'retry'
])

const form = reactive({ keyword: '', status: 'ALL', priority: 'ALL' })
const expandedId = ref('')

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.priority = 'ALL'
  emit('reset')
}

function actionsOf(item) {
  return purchaseActionStates(item, { permissionSet: props.permissionSet, kind: 'requisition' })
}

const PRIORITY_META = {
  HIGH: { label: '高', tone: 'danger' },
  MEDIUM: { label: '中', tone: 'warn' },
  LOW: { label: '低', tone: 'gray' }
}
</script>

<template>
  <section>
    <div v-if="summary" class="scm-stat-grid">
      <div class="scm-stat">
        <span class="scm-stat-label">请购单总数</span>
        <strong class="scm-stat-value">{{ summary.total }}</strong>
        <div class="scm-stat-foot"><span>草稿 {{ summary.draft }}</span><span class="scm-warn-text">待审批 {{ summary.pending }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已批准</span>
        <strong class="scm-stat-value">{{ summary.approved }}</strong>
        <div class="scm-stat-foot"><span>可转采购订单</span><span class="scm-ok-text">按需执行</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">请购预算合计</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.amount) }}</strong>
        <div class="scm-stat-foot"><span>含税估算</span><span class="scm-muted">CNY</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="请购写操作已按权限收起"
      description="当前角色可查看请购单，以下入口已隐藏或禁用："
    />

    <div class="scm-toolbar scm-toolbar-stack">
      <div class="scm-filter-row scm-filter-grid">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <span class="scm-search">
            <input v-model="form.keyword" class="scm-input" type="search" placeholder="单号 / 部门 / 申请人 / 用途" @keyup.enter="search" />
          </span>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">状态</span>
          <select v-model="form.status" class="scm-select">
            <option value="ALL">全部状态</option>
            <option v-for="item in REQUISITION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">优先级</span>
          <select v-model="form.priority" class="scm-select">
            <option value="ALL">全部优先级</option>
            <option value="HIGH">高</option>
            <option value="MEDIUM">中</option>
            <option value="LOW">低</option>
          </select>
        </label>
        <div class="scm-filter-actions">
          <button class="scm-btn primary" type="button" @click="search">查询</button>
          <button class="scm-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!permissionSet?.has('scm:purchase:write')"
          :title="!permissionSet?.has('scm:purchase:write') ? '缺少权限 scm:purchase:write，无法新建请购单' : ''"
          @click="emit('create')"
        >
          新建请购单
        </button>
        <button class="scm-btn" type="button" @click="emit('search', { ...form })">刷新</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载请购单…" />
    <StatusState v-else-if="error" state="error" title="请购单加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="没有匹配的请购单" description="尝试调整状态、优先级或关键词。">
      <template #action><button class="scm-btn" type="button" @click="reset">重置筛选</button></template>
    </StatusState>

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>请购单</th>
              <th>部门 / 申请人</th>
              <th>需求日期</th>
              <th>优先级</th>
              <th class="scm-cell-amount">预算金额</th>
              <th>状态</th>
              <th>审批</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="item in items" :key="item.id">
              <tr class="is-clickable" @click="expandedId = expandedId === item.id ? '' : item.id">
                <td>
                  <div class="scm-cell-main">
                    <strong class="scm-cell-no">{{ item.no }}</strong>
                    <span class="scm-cell-sub">{{ item.purpose || '—' }}</span>
                    <span class="scm-cell-sub">{{ item.lines?.length ? `${item.lines.length} 行明细` : '明细见详情' }}</span>
                  </div>
                </td>
                <td>
                  <div class="scm-cell-main">
                    <span>{{ item.department }}</span>
                    <span class="scm-cell-sub">{{ item.requester }}</span>
                  </div>
                </td>
                <td class="scm-cell-date">{{ dateText(item.needByDate) }}</td>
                <td>
                  <span class="scm-badge" :class="PRIORITY_META[item.priority]?.tone || 'gray'">
                    {{ PRIORITY_META[item.priority]?.label || '中' }}
                  </span>
                </td>
                <td class="scm-cell-amount scm-num">{{ currency(item.budget) }}</td>
                <td><StatusBadge kind="requisition" :value="item.status" /></td>
                <td>
                  <div class="scm-cell-main">
                    <span>{{ item.approver || '—' }}</span>
                    <span class="scm-cell-sub">{{ item.approvedAt ? dateText(item.approvedAt) : '待审批' }}</span>
                  </div>
                </td>
                <td class="scm-actions-cell" @click.stop>
                  <button class="scm-btn small" type="button" @click="expandedId = expandedId === item.id ? '' : item.id">明细</button>
                  <button
                    v-if="item.status === 'DRAFT' && actionsOf(item).submit.visible"
                    class="scm-btn small"
                    type="button"
                    :disabled="!actionsOf(item).submit.allowed"
                    :title="actionsOf(item).submit.reason"
                    @click="emit('submit', item)"
                  >
                    提交审批
                  </button>
                  <button
                    v-if="item.status === 'PENDING_APPROVAL' && actionsOf(item).approve.visible"
                    class="scm-btn small primary"
                    type="button"
                    :disabled="!actionsOf(item).approve.allowed"
                    :title="actionsOf(item).approve.reason"
                    @click="emit('approve', item)"
                  >
                    审批
                  </button>
                  <button
                    v-if="item.status === 'APPROVED'"
                    class="scm-btn small"
                    type="button"
                    :disabled="!permissionSet?.has('scm:purchase:write')"
                    title="将已批准请购单转为采购订单"
                    @click="emit('convert', item)"
                  >
                    转订单
                  </button>
                </td>
              </tr>
              <tr v-if="expandedId === item.id" class="scm-expand-row">
                <td colspan="8">
                  <div class="scm-expand-panel">
                    <p class="scm-muted" style="margin-bottom: 8px;">
                      用途：{{ item.purpose || '—' }} · 预算 {{ amount(item.budget) }} CNY · 备注 {{ item.comment || '—' }}
                    </p>
                    <table class="scm-mini-table">
                      <thead>
                        <tr>
                          <th>物料编码</th>
                          <th>物料名称</th>
                          <th>规格</th>
                          <th class="scm-cell-amount">数量</th>
                          <th class="scm-cell-amount">估算单价</th>
                          <th class="scm-cell-amount">金额</th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr v-for="line in item.lines" :key="line.id">
                          <td class="scm-cell-no">{{ line.materialCode }}</td>
                          <td>{{ line.materialName }}</td>
                          <td class="scm-muted">{{ line.spec }}</td>
                          <td class="scm-cell-amount scm-num">{{ line.quantity }} {{ line.unit }}</td>
                          <td class="scm-cell-amount scm-num">{{ currency(line.estimatedPrice) }}</td>
                          <td class="scm-cell-amount scm-num">{{ currency(line.amount) }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
      <Pager
        :total="total"
        :page="page"
        :size="size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />
    </template>
  </section>
</template>
