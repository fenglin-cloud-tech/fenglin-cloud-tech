<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { TRANSPORT_MODES } from '../../constants'
import { amount, compactCurrency, percent, quantity, timeText } from '../../format'

const props = defineProps({
  waybills: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {}, selected: null }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'open', 'advance', 'sign', 'back', 'retry', 'retry-detail'])

const filters = reactive({
  keyword: props.waybills.filters?.keyword || '',
  status: props.waybills.filters?.status || 'ALL'
})

const canWrite = computed(() => Boolean(props.permissionSet?.has('scm:logistics:write')))
const summary = computed(() => props.waybills.summary || {})
const selected = computed(() => props.waybills.selected)
const modeLabel = value => TRANSPORT_MODES.find(item => item.value === value)?.label || value

const canAdvance = computed(() => ['CREATED', 'PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(selected.value?.status))
const canSign = computed(() => ['PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(selected.value?.status))

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  emit('search', { ...filters })
}

defineExpose({ search, reset })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">运单总数</span>
        <strong class="scm-stat-value">{{ summary.total || 0 }}</strong>
        <div class="scm-stat-foot"><span>含已签收与退回</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">在途运单</span>
        <strong class="scm-stat-value">{{ summary.inTransit || 0 }}</strong>
        <div class="scm-stat-foot"><span>揽收 / 运输 / 派送</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">已签收</span>
        <strong class="scm-stat-value scm-ok-text">{{ summary.signed || 0 }}</strong>
        <div class="scm-stat-foot"><span>回单已上传</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">异常运单</span>
        <strong class="scm-stat-value scm-danger-text">{{ summary.exception || 0 }}</strong>
        <div class="scm-stat-foot"><span>需异常单跟踪</span><span class="scm-muted">联动赔付</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">运单运费</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.freight) }}</strong>
        <div class="scm-stat-foot"><span>待进入月度对账</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="运单作业已按权限收起"
      description="当前角色可查看运单与轨迹，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="运单号 / 计划号 / 收发货方" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">运单状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部</option>
            <option value="CREATED">待揽收</option>
            <option value="PICKED_UP">已揽收</option>
            <option value="IN_TRANSIT">运输中</option>
            <option value="OUT_FOR_DELIVERY">派送中</option>
            <option value="SIGNED">已签收</option>
            <option value="EXCEPTION">运输异常</option>
            <option value="RETURNED">已退回</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <span class="scm-muted" style="font-size: 11.5px;">轨迹节点由承运商回传，异常自动置为运输异常</span>
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <template v-if="selected">
      <div class="scm-back-line">
        <button class="scm-btn small" type="button" @click="emit('back')">← 返回运单列表</button>
        <span class="scm-muted">{{ selected.no }} · {{ selected.sender }} → {{ selected.receiver }}</span>
      </div>

      <div class="scm-detail-hero">
        <div>
          <span class="scm-kicker">WAYBILL TRACKING</span>
          <div class="scm-detail-title">{{ selected.no }}</div>
          <div class="scm-hero-meta">
            <span>{{ selected.carrierName }}</span>
            <span>{{ modeLabel(selected.mode) }} · {{ selected.laneCode }}</span>
            <span>{{ selected.sender }} → {{ selected.receiver }}</span>
          </div>
        </div>
        <div style="text-align: right;">
          <StatusBadge kind="waybill" :value="selected.status" />
          <div class="scm-hero-amount">{{ amount(selected.freight) }}</div>
          <div class="scm-hero-meta"><span>运费 · {{ selected.pieces }} 件</span></div>
        </div>
      </div>

      <div class="scm-progress-row" style="margin: 4px 0 14px;">
        <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(selected.progress || 0) * 100)}%` }"></i></div>
        <span class="scm-num">运输进度 {{ percent(selected.progress) }}</span>
      </div>

      <div class="scm-inventory-split">
        <div class="scm-card">
          <div class="scm-card-head">
            <h3>运单信息</h3>
            <span class="scm-head-note">{{ selected.nodeCount }} 个轨迹节点</span>
          </div>
          <div class="scm-card-body">
            <dl class="scm-kv">
              <div class="scm-kv-item"><dt class="scm-kv-label">关联计划</dt><dd class="scm-kv-value scm-cell-no">{{ selected.planNo || '—' }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">收货人</dt><dd class="scm-kv-value">{{ selected.consignee }} {{ selected.consigneePhone }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">件数 / 重量</dt><dd class="scm-kv-value scm-num">{{ selected.pieces }} 件 · {{ quantity(selected.weight) }} kg</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">体积</dt><dd class="scm-kv-value scm-num">{{ quantity(selected.volume) }} m³</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">预计到达</dt><dd class="scm-kv-value">{{ timeText(selected.estimatedArrival) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">签收信息</dt><dd class="scm-kv-value">{{ selected.signedAt ? `${selected.signer} · ${timeText(selected.signedAt)}` : '未签收' }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">保价</dt><dd class="scm-kv-value">{{ selected.insured ? `已保价 · ${amount(selected.insuranceFee)}` : '未保价' }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">创建时间</dt><dd class="scm-kv-value">{{ timeText(selected.createdAt) }}</dd></div>
              <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ selected.remark || '—' }}</dd></div>
            </dl>
             <div class="scm-rfq-actions" style="margin-top: 12px;">
              <button
                class="scm-btn small"
                type="button"
                :disabled="!canWrite || !canAdvance"
                :title="!canWrite ? '缺少权限 scm:logistics:write' : !canAdvance ? '运单已签收、异常或退回，无法继续推进节点' : ''"
                @click="emit('advance', selected)"
              >
                推进轨迹节点
              </button>
              <button
                class="scm-btn small primary"
                type="button"
                :disabled="!canWrite || !canSign"
                :title="!canWrite ? '缺少权限 scm:logistics:write' : !canSign ? '仅已揽收、运输中或派送中的运单可签收' : ''"
                @click="emit('sign', selected)"
              >
                确认签收
              </button>
            </div>
          </div>
        </div>

        <div class="scm-card">
          <div class="scm-card-head">
            <h3>轨迹时间线</h3>
            <span class="scm-head-note">最新节点置底</span>
          </div>
          <div class="scm-card-body">
            <StatusState v-if="waybills.selectedLoading" state="loading" title="正在加载轨迹…" />
            <StatusState v-else-if="waybills.selectedError" state="error" title="轨迹加载失败" :description="waybills.selectedError" @retry="emit('retry-detail')" />
            <div v-else-if="!selected.tracking.length" class="scm-empty-inline">暂无轨迹节点，等待承运商回传。</div>
            <div v-else class="scm-timeline">
              <div v-for="node in selected.tracking" :key="`${node.at}-${node.code}`" class="scm-timeline-item">
                <div class="scm-timeline-head">
                  <strong>{{ node.node }}</strong>
                  <span class="scm-num">{{ node.code }}</span>
                  <time>{{ timeText(node.at) }}</time>
                </div>
                <p class="scm-timeline-detail">{{ node.location }} · {{ node.operator }}</p>
                <p class="scm-timeline-comment">{{ node.description }}</p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </template>

    <template v-else>
      <StatusState v-if="waybills.loading" state="loading" title="正在加载运单…" />
      <StatusState v-else-if="waybills.error" state="error" title="运单加载失败" :description="waybills.error" @retry="emit('retry')" />
      <StatusState v-else-if="!waybills.items.length" state="empty" title="暂无运单" description="运输计划发运后自动生成运单，或调整筛选条件。" />

      <template v-else>
        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>运单号</th>
                <th>承运商</th>
                <th>发货 → 收货</th>
                <th class="scm-cell-amount">件数</th>
                <th class="scm-cell-amount">重量</th>
                <th class="scm-cell-amount">运费</th>
                <th>最新节点</th>
                <th>状态</th>
                <th class="scm-actions-cell">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in waybills.items" :key="item.id">
                <td>
                  <div class="scm-cell-main">
                    <strong class="scm-cell-no">{{ item.no }}</strong>
                    <span class="scm-cell-sub">{{ item.planNo }}</span>
                  </div>
                </td>
                <td>{{ item.carrierName }}</td>
                <td>
                  <div class="scm-cell-main">
                    <span>{{ item.sender }} → {{ item.receiver }}</span>
                    <span class="scm-cell-sub">{{ item.consignee }}</span>
                  </div>
                </td>
                <td class="scm-cell-amount scm-num">{{ quantity(item.pieces) }}</td>
                <td class="scm-cell-amount scm-num">{{ quantity(item.weight) }} kg</td>
                <td class="scm-cell-amount scm-num">{{ amount(item.freight) }}</td>
                <td>
                  <div class="scm-cell-main">
                    <span>{{ item.latestNode?.node || '—' }}</span>
                    <span class="scm-cell-sub">{{ timeText(item.latestNode?.at) }}</span>
                  </div>
                </td>
                <td><StatusBadge kind="waybill" :value="item.status" /></td>
                <td class="scm-actions-cell">
                  <button class="scm-btn small" type="button" @click="emit('open', item.id)">轨迹详情</button>
                  <button
                    class="scm-btn small"
                    type="button"
                    :disabled="!canWrite || !['PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY'].includes(item.status)"
                    :title="!canWrite ? '缺少权限 scm:logistics:write' : '仅已揽收、运输中或派送中的运单可签收'"
                    @click="emit('sign', item)"
                  >
                    签收
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="waybills.total"
          :page="waybills.page"
          :size="waybills.size"
          @change="page => emit('page-change', page)"
          @size-change="size => emit('size-change', size)"
        />
      </template>
    </template>
  </section>
</template>
