<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { EXCEPTION_TYPES } from '../../constants'
import { amount, compactCurrency, percent, timeText } from '../../format'

const props = defineProps({
  exceptions: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {}, selected: null }) },
  waybills: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'select', 'create', 'handle', 'claim', 'retry'])

const filters = reactive({
  keyword: props.exceptions.filters?.keyword || '',
  status: props.exceptions.filters?.status || 'ALL',
  type: props.exceptions.filters?.type || 'ALL'
})

const createOpen = ref(false)
const claimOpen = ref(false)
const formError = ref('')
const claimError = ref('')

const form = reactive({
  waybillNo: '',
  type: 'DELAY',
  level: 'MEDIUM',
  occurredAt: '',
  location: '',
  description: '',
  cargoValue: 0,
  claimAmount: 0
})

const claimForm = reactive({ approvedAmount: 0, resolution: '' })

const canWrite = computed(() => Boolean(props.permissionSet?.has('scm:logistics:write')))
const canClaim = computed(() => Boolean(props.permissionSet?.has('scm:logistics:claim')))
const summary = computed(() => props.exceptions.summary || {})
const selected = computed(() => props.exceptions.selected || null)

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  filters.type = 'ALL'
  emit('search', { ...filters })
}

function openCreate() {
  formError.value = ''
  Object.assign(form, {
    waybillNo: props.waybills[0]?.no || '',
    type: 'DELAY',
    level: 'MEDIUM',
    occurredAt: '',
    location: '',
    description: '',
    cargoValue: 0,
    claimAmount: 0
  })
  createOpen.value = true
}

function submitCreate() {
  formError.value = ''
  if (!form.waybillNo.trim()) {
    formError.value = '请选择或填写关联运单号'
    return
  }
  if (!form.description.trim()) {
    formError.value = '请填写异常描述'
    return
  }
  emit('create', { ...form })
  createOpen.value = false
}

function openClaim(item) {
  claimError.value = ''
  claimForm.approvedAmount = Number(item.claimAmount || 0)
  claimForm.resolution = ''
  emit('select', item)
  claimOpen.value = true
}

function submitClaim() {
  claimError.value = ''
  if (!(Number(claimForm.approvedAmount) >= 0)) {
    claimError.value = '请填写核定赔付金额'
    return
  }
  emit('claim', selected.value, {
    approvedAmount: Number(claimForm.approvedAmount),
    resolution: claimForm.resolution || '承运商按核定金额赔付'
  })
  claimOpen.value = false
}

defineExpose({ submitCreate, submitClaim })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">异常单</span>
        <strong class="scm-stat-value">{{ summary.total || 0 }}</strong>
        <div class="scm-stat-foot"><span>待处理 {{ summary.open || 0 }}</span><span class="scm-muted">处理中 {{ summary.processing || 0 }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已结案</span>
        <strong class="scm-stat-value scm-ok-text">{{ summary.closed || 0 }}</strong>
        <div class="scm-stat-foot"><span>赔付凭证已归档</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">索赔金额</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.claimAmount) }}</strong>
        <div class="scm-stat-foot"><span>按货值与损失申报</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已核定赔付</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.approvedAmount) }}</strong>
        <div class="scm-stat-foot"><span>承运商确认金额</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">主要异常类型</span>
        <strong class="scm-stat-value">破损 · 延误</strong>
        <div class="scm-stat-foot"><span>零担破损率偏高</span><span class="scm-muted">旺季延误</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="异常处理与赔付已按权限收起"
      description="当前角色可查看异常单与处理轨迹，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="异常单号 / 运单号 / 描述" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">异常类型</span>
          <select v-model="filters.type" class="scm-select">
            <option value="ALL">全部</option>
            <option v-for="item in EXCEPTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">处理状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="OPEN">待处理</option>
            <option value="PROCESSING">处理中</option>
            <option value="CLAIMING">理赔中</option>
            <option value="CLOSED">已结案</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少权限 scm:logistics:write'"
          @click="openCreate"
        >
          上报异常
        </button>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="exceptions.loading" state="loading" title="正在加载运输异常…" />
    <StatusState v-else-if="exceptions.error" state="error" title="运输异常加载失败" :description="exceptions.error" @retry="emit('retry')" />
    <StatusState v-else-if="!exceptions.items.length" state="empty" title="暂无运输异常" description="运单发生延误、破损、少件等问题时在此登记并跟踪赔付。" />

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>异常单 / 运单</th>
              <th>承运商</th>
              <th>类型 · 等级</th>
              <th class="scm-cell-amount">货值</th>
              <th class="scm-cell-amount">索赔 / 核定</th>
              <th>发生时间</th>
              <th>状态</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in exceptions.items"
              :key="item.id"
              :class="{ 'is-selected': selected?.id === item.id }"
              @click="emit('select', item)"
            >
              <td>
                <div class="scm-cell-main">
                  <strong class="scm-cell-no">{{ item.no }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.waybillNo }}</span>
                </div>
              </td>
              <td>{{ item.carrierName }}</td>
              <td>
                <div class="scm-rfq-meta">
                  <StatusBadge kind="exceptionType" :value="item.type" />
                  <StatusBadge kind="exceptionLevel" :value="item.level" />
                </div>
              </td>
              <td class="scm-cell-amount scm-num">{{ amount(item.cargoValue) }}</td>
              <td class="scm-cell-amount scm-num">{{ amount(item.claimAmount) }} / {{ amount(item.approvedAmount) }}</td>
              <td class="scm-cell-date">{{ timeText(item.occurredAt) }}</td>
              <td><StatusBadge kind="exception" :value="item.status" /></td>
              <td class="scm-actions-cell" @click.stop>
                <button
                  class="scm-btn small"
                  type="button"
                  :disabled="!canWrite || ['CLOSED', 'CLAIMING'].includes(item.status)"
                  :title="!canWrite ? '缺少权限 scm:logistics:write' : ['CLOSED', 'CLAIMING'].includes(item.status) ? '已结案或理赔中的异常不可重复处理' : ''"
                  @click="emit('handle', item)"
                >
                  推进处理
                </button>
                <button
                  class="scm-btn small primary"
                  type="button"
                  :disabled="!canClaim || item.status === 'CLOSED'"
                  :title="!canClaim ? '缺少权限 scm:logistics:claim' : item.status === 'CLOSED' ? '该异常已结案，无法再发起赔付' : ''"
                  @click="openClaim(item)"
                >
                  登记赔付
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="exceptions.total"
        :page="exceptions.page"
        :size="exceptions.size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />

      <div v-if="selected" class="scm-inventory-split" style="margin-top: 14px;">
        <div class="scm-card">
          <div class="scm-card-head">
            <div>
              <h3>{{ selected.no }} · {{ selected.carrierName }}</h3>
              <span class="scm-head-note">{{ selected.waybillNo }} · {{ selected.location }} · 负责人 {{ selected.owner }}</span>
            </div>
            <StatusBadge kind="exception" :value="selected.status" />
          </div>
          <div class="scm-card-body">
            <p class="scm-info-text">{{ selected.description }}</p>
            <dl class="scm-kv">
              <div class="scm-kv-item"><dt class="scm-kv-label">异常类型</dt><dd class="scm-kv-value"><StatusBadge kind="exceptionType" :value="selected.type" /></dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">严重等级</dt><dd class="scm-kv-value"><StatusBadge kind="exceptionLevel" :value="selected.level" /></dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">货值</dt><dd class="scm-kv-value scm-num">{{ amount(selected.cargoValue) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">索赔金额</dt><dd class="scm-kv-value scm-num">{{ amount(selected.claimAmount) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">核定赔付</dt><dd class="scm-kv-value scm-num">{{ amount(selected.approvedAmount) }} · {{ percent(selected.claimRate) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">处理时间</dt><dd class="scm-kv-value">{{ timeText(selected.handledAt) }}</dd></div>
              <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">处理结论</dt><dd class="scm-kv-value">{{ selected.resolution || '待承运商反馈' }}</dd></div>
            </dl>
          </div>
        </div>
        <div class="scm-card">
          <div class="scm-card-head">
            <h3>处理轨迹</h3>
            <span class="scm-head-note">{{ selected.nodeCount }} 个节点</span>
          </div>
          <div class="scm-card-body">
            <div class="scm-timeline">
              <div v-for="node in selected.timeline" :key="`${node.at}-${node.node}`" class="scm-timeline-item">
                <div class="scm-timeline-head">
                  <strong>{{ node.node }}</strong>
                  <time>{{ timeText(node.at) }}</time>
                </div>
                <p class="scm-timeline-detail">{{ node.operator }}</p>
                <p class="scm-timeline-comment">{{ node.description }}</p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </template>

    <div v-if="createOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="上报运输异常">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>上报运输异常</h2><p>登记运单异常并关联赔付预估，运单状态自动置为运输异常。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="formError" class="scm-dialog-error" role="alert">{{ formError }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label scm-required">关联运单</span>
              <select v-model="form.waybillNo" class="scm-select">
                <option value="">选择运单</option>
                <option v-for="item in waybills" :key="item.id" :value="item.no">{{ item.no }} · {{ item.carrierName }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">异常类型</span>
              <select v-model="form.type" class="scm-select">
                <option v-for="item in EXCEPTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">严重等级</span>
              <select v-model="form.level" class="scm-select">
                <option value="HIGH">高</option>
                <option value="MEDIUM">中</option>
                <option value="LOW">低</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">发生时间</span><input v-model="form.occurredAt" class="scm-input" type="datetime-local" /></label>
            <label class="scm-field"><span class="scm-field-label">发生地点</span><input v-model="form.location" class="scm-input" placeholder="合肥分拨中心" /></label>
            <label class="scm-field"><span class="scm-field-label">货值 (元)</span><input v-model.number="form.cargoValue" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">索赔金额 (元)</span><input v-model.number="form.claimAmount" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field span-2">
              <span class="scm-field-label scm-required">异常描述</span>
              <textarea v-model="form.description" class="scm-textarea" rows="3" placeholder="描述异常现象、涉及件数与初步判断"></textarea>
            </label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">上报后可在异常单详情中推进处理与登记赔付。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="createOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitCreate">提交异常</button>
          </div>
        </footer>
      </div>
    </div>

    <div v-if="claimOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="登记赔付">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>登记赔付</h2><p>{{ selected?.no }} · 索赔金额 {{ amount(selected?.claimAmount) }}</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="claimOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="claimError" class="scm-dialog-error" role="alert">{{ claimError }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label">核定赔付金额 (元)</span>
              <input v-model.number="claimForm.approvedAmount" class="scm-input" type="number" min="0" />
            </label>
            <label class="scm-field span-2">
              <span class="scm-field-label">处理结论</span>
              <textarea v-model="claimForm.resolution" class="scm-textarea" rows="3" placeholder="例如：承运商按申报价值赔付，财务确认收款后结案"></textarea>
            </label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">核定后异常单进入理赔中，财务确认收款后可结案。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="claimOpen = false">取消</button>
            <button class="scm-btn primary" type="button" @click="submitClaim">确认赔付</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
