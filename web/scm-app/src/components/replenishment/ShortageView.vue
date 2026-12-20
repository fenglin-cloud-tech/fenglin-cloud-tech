<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { percent, quantity, dateText } from '../../format'

const props = defineProps({
  shortages: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, alerts: [], filters: {}, selectedId: '' }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'select', 'create-suggestion', 'retry'])

const filters = reactive({
  keyword: props.shortages.filters?.keyword || '',
  status: props.shortages.filters?.status || 'ALL'
})

const dialogOpen = ref(false)
const formError = ref('')
const context = ref(null)

const form = reactive({
  quantity: 0,
  urgency: 'HIGH',
  requiredAt: '',
  reason: ''
})

const summary = computed(() => props.shortages.summary || {})
const selected = computed(() =>
  props.shortages.items.find(item => item.id === props.shortages.selectedId) || props.shortages.items[0] || null)
const canCreate = computed(() => Boolean(props.permissionSet?.has('scm:replenish:write')))
const alerts = computed(() => props.shortages.alerts || [])

const levelMeta = {
  CRITICAL: { label: '紧急', tone: 'danger' },
  HIGH: { label: '高', tone: 'warn' },
  MEDIUM: { label: '中', tone: 'info' }
}

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  emit('search', { ...filters })
}

function openCreate(line, order) {
  formError.value = ''
  context.value = { line, order }
  Object.assign(form, {
    quantity: Number(line.shortageQty || 0),
    urgency: Number(line.shortageRate || 0) >= 0.15 ? 'HIGH' : 'MEDIUM',
    requiredAt: line.requiredAt || order.planDate || '',
    reason: `${order.no} 欠料 ${line.shortageQty} ${line.unit}，可用 ${line.availableQty} 低于需求 ${line.requiredQty}`
  })
  dialogOpen.value = true
}

function submitCreate() {
  formError.value = ''
  if (!(Number(form.quantity) > 0)) {
    formError.value = '建议数量必须大于 0'
    return
  }
  emit('create-suggestion', {
    type: 'REPLENISH',
    materialId: context.value?.line?.materialId,
    warehouseId: context.value?.order?.warehouseId,
    quantity: Number(form.quantity),
    urgency: form.urgency,
    requiredAt: form.requiredAt,
    reason: form.reason,
    sourceRef: context.value?.order?.no
  })
  dialogOpen.value = false
}

defineExpose({ submitCreate })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">齐套订单</span>
        <strong class="scm-stat-value scm-ok-text">{{ summary.readyOrders || 0 }}</strong>
        <div class="scm-stat-foot"><span>共 {{ summary.total || 0 }} 张生产订单</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">缺料订单</span>
        <strong class="scm-stat-value scm-danger-text">{{ summary.shortageOrders || 0 }}</strong>
        <div class="scm-stat-foot"><span>需插单或调拨</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">缺料行</span>
        <strong class="scm-stat-value">{{ summary.shortageLines || 0 }}</strong>
        <div class="scm-stat-foot"><span>紧急 {{ summary.criticalLines || 0 }} 行</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">平均齐套率</span>
        <strong class="scm-stat-value">{{ percent(summary.readiness) }}</strong>
        <div class="scm-stat-foot"><span>按订单齐套行占比</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">缺料处理</span>
        <strong class="scm-stat-value">补货 · 调拨</strong>
        <div class="scm-stat-foot"><span>一键转补货建议</span><span class="scm-muted">联动策略</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="缺料转补货已按权限收起"
      description="当前角色可查看缺料与齐套预警，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="生产订单 / 产品 / 仓库" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">齐套状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="READY">齐套</option>
            <option value="PARTIAL">部分缺料</option>
            <option value="SHORTAGE">缺料停线</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <span class="scm-muted" style="font-size: 11.5px;">缺料建议同时考虑替换料与在途到货</span>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="shortages.loading" state="loading" title="正在加载缺料与齐套预警…" />
    <StatusState v-else-if="shortages.error" state="error" title="齐套预警加载失败" :description="shortages.error" @retry="emit('retry')" />
    <StatusState v-else-if="!shortages.items.length" state="empty" title="暂无生产订单齐套数据" description="生产计划下达后按 BOM 展开缺料与齐套情况。" />

    <template v-else>
      <div class="scm-inventory-split">
        <div class="scm-warehouse-list">
          <button
            v-for="order in shortages.items"
            :key="order.id"
            class="scm-warehouse-card"
            :class="{ 'is-active': selected?.id === order.id }"
            type="button"
            @click="emit('select', order.id)"
          >
            <div class="scm-warehouse-head">
              <div>
                <strong>{{ order.no }}</strong>
                <span class="scm-cell-sub">{{ order.productName }}</span>
              </div>
              <StatusBadge kind="kitting" :value="order.status" />
            </div>
            <div class="scm-warehouse-meta">
              <span>计划 {{ order.planQty }} 台</span>
              <span>{{ dateText(order.planDate) }} 上线</span>
              <span>{{ order.warehouseName }}</span>
            </div>
            <div class="scm-progress-row">
              <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(order.readiness || 0) * 100)}%` }"></i></div>
              <span class="scm-num">齐套 {{ percent(order.readiness) }}</span>
            </div>
            <div class="scm-warehouse-value">
              缺料 <strong class="scm-num scm-danger-text">{{ order.shortageCount }} 行 / {{ quantity(order.shortageQty) }}</strong>
            </div>
          </button>
        </div>

        <div v-if="selected" class="scm-warehouse-detail">
          <div class="scm-card">
            <div class="scm-card-head">
              <div>
                <h3>{{ selected.no }} · {{ selected.productName }}</h3>
                <span class="scm-head-note">{{ selected.productCode }} · 计划 {{ selected.planQty }} 台 · {{ dateText(selected.planDate) }}</span>
              </div>
              <StatusBadge kind="kitting" :value="selected.status" />
            </div>
            <div class="scm-card-body" style="padding: 0;">
              <table class="scm-mini-table">
                <thead>
                  <tr>
                    <th>物料</th>
                    <th class="scm-cell-amount">需求</th>
                    <th class="scm-cell-amount">可用</th>
                    <th class="scm-cell-amount">缺料</th>
                    <th>需求日期</th>
                    <th>替代料</th>
                    <th class="scm-actions-cell">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="line in selected.lines" :key="line.materialCode">
                    <td>
                      <div class="scm-cell-main">
                        <strong>{{ line.materialName }}</strong>
                        <span class="scm-cell-sub scm-cell-no">{{ line.materialCode }}</span>
                      </div>
                    </td>
                    <td class="scm-cell-amount scm-num">{{ quantity(line.requiredQty) }} {{ line.unit }}</td>
                    <td class="scm-cell-amount scm-num">{{ quantity(line.availableQty) }}</td>
                    <td class="scm-cell-amount scm-num" :class="{ 'scm-danger-text': Number(line.shortageQty) > 0 }">{{ quantity(line.shortageQty) }}</td>
                    <td class="scm-cell-date">{{ dateText(line.requiredAt) }}</td>
                    <td>{{ line.substitute || '—' }}</td>
                    <td class="scm-actions-cell">
                      <button
                        class="scm-btn small"
                        type="button"
                        :disabled="!canCreate || Number(line.shortageQty) <= 0"
                        :title="!canCreate ? '缺少权限 scm:replenish:write' : Number(line.shortageQty) <= 0 ? '该物料已齐套，无需补货' : ''"
                        @click="openCreate(line, selected)"
                      >
                        转补货建议
                      </button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>

      <Pager
        :total="shortages.total"
        :page="shortages.page"
        :size="shortages.size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />

      <div class="scm-card" style="margin-top: 14px;">
        <div class="scm-card-head">
          <h3>缺料明细预警</h3>
          <span class="scm-head-note">{{ alerts.length }} 行 · 按缺料数量排序</span>
        </div>
        <div class="scm-card-body" style="padding: 0;">
          <div v-if="!alerts.length" class="scm-empty-inline">所有生产订单物料齐套，无需补货。</div>
          <table v-else class="scm-mini-table">
            <thead>
              <tr>
                <th>生产订单</th>
                <th>物料</th>
                <th class="scm-cell-amount">需求 / 可用</th>
                <th class="scm-cell-amount">缺料</th>
                <th>需求日期</th>
                <th>替代料</th>
                <th>级别</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="alert in alerts" :key="`${alert.orderNo}-${alert.materialCode}`">
                <td class="scm-cell-no">{{ alert.orderNo }}</td>
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ alert.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ alert.materialCode }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ quantity(alert.requiredQty) }} / {{ quantity(alert.availableQty) }}</td>
                <td class="scm-cell-amount scm-num scm-danger-text">{{ quantity(alert.shortageQty) }} {{ alert.unit }}</td>
                <td class="scm-cell-date">{{ dateText(alert.requiredAt) }}</td>
                <td>{{ alert.substitute }}</td>
                <td><span class="scm-badge" :class="levelMeta[alert.level]?.tone || 'gray'">{{ levelMeta[alert.level]?.label || alert.level }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <div v-if="dialogOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="缺料转补货建议">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div>
            <h2>缺料转补货建议 · {{ context?.line?.materialName }}</h2>
            <p>{{ context?.order?.no }} · 可用 {{ quantity(context?.line?.availableQty) }} / 需求 {{ quantity(context?.line?.requiredQty) }} {{ context?.line?.unit }}</p>
          </div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="dialogOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="formError" class="scm-dialog-error" role="alert">{{ formError }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label">建议数量 ({{ context?.line?.unit }})</span>
              <input v-model.number="form.quantity" class="scm-input" type="number" min="0" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">紧急度</span>
              <select v-model="form.urgency" class="scm-select">
                <option value="HIGH">高</option>
                <option value="MEDIUM">中</option>
                <option value="LOW">低</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">需求日期</span><input v-model="form.requiredAt" class="scm-input" type="date" /></label>
            <label class="scm-field span-2">
              <span class="scm-field-label">建议说明</span>
              <textarea v-model="form.reason" class="scm-textarea" rows="3"></textarea>
            </label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">生成后进入补货建议列表，需审批后执行。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="dialogOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitCreate">生成建议</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
