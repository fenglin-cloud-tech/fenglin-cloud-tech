<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { ASSET_ACTIONS, DEPRECIATION_METHOD_LABELS } from '../constants'
import { assetActionState } from '../permissions'
import { currency, dateText, integer, percent, timelineTime } from '../format'

const props = defineProps({
  asset: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  can: { type: Function, default: () => () => false }
})

const emit = defineEmits(['back', 'retry', 'action'])

const actionStates = computed(() => assetActionState(props.asset, { can: props.can }))

const visibleActions = computed(() =>
  ASSET_ACTIONS.map(action => ({ ...action, ...(actionStates.value[action.key] || {}) })).filter(
    action => action.visible
  )
)

const schedule = computed(() => [...(props.asset?.depreciationSchedule || [])].reverse())
const timeline = computed(() => props.asset?.timeline || [])
const attachments = computed(() => props.asset?.attachments || [])

const lifeRatio = computed(() => {
  const life = Number(props.asset?.usefulLifeMonths) || 0
  return life ? Math.min(1, (Number(props.asset?.usedMonths) || 0) / life) : 0
})

const netValueRatio = computed(() => {
  const original = Number(props.asset?.originalValue) || 0
  return original ? (Number(props.asset?.netValue) || 0) / original : 0
})

const statusNote = computed(() => {
  if (!props.asset) {
    return ''
  }
  if (props.asset.status === 'BORROWED') {
    return `借出至 ${props.asset.borrowedBy || '—'}，归还后恢复在用或在库`
  }
  if (props.asset.status === 'REPAIRING') {
    return `${props.asset.repairVendor || '服务商'} 维修中`
  }
  if (props.asset.status === 'LOST') {
    return '盘点盘亏已核销，资产转为「盘亏待处置」，可继续办理报废处置'
  }
  if (props.asset.status === 'DISPOSED') {
    return `已于 ${dateText(props.asset.scrapDate || props.asset.disposedAt)} 完成${props.asset.disposeType === 'SALE' ? '出售' : '报废'}处置`
  }
  if (props.asset.status === 'IDLE') {
    return '资产在库，可办理领用、调拨或借用'
  }
  return '资产正常在用'
})
</script>

<template>
  <div class="eam-back-line">
    <button class="eam-link" type="button" @click="emit('back')">← 返回资产台账</button>
    <span>/</span>
    <span>{{ asset?.assetNo || '资产详情' }}</span>
  </div>

  <StatusState v-if="loading" state="loading" title="正在加载资产卡片…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="资产详情加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else-if="asset">
    <header class="eam-detail-head">
      <div class="eam-detail-title">
        <h2>{{ asset.name }}</h2>
        <div class="eam-detail-meta">
          <span class="eam-cell-no">{{ asset.assetNo }}</span>
          <StatusBadge :value="asset.status" />
          <span>{{ asset.categoryName }}</span>
          <span>·</span>
          <span>{{ asset.departmentName }}</span>
          <span>·</span>
          <span>{{ asset.locationName }}</span>
        </div>
        <div class="eam-inline-note" style="margin-top: 10px;">
          <span aria-hidden="true">◆</span>
          <span>{{ statusNote }}</span>
        </div>
      </div>
      <div class="eam-detail-actions">
        <button
          v-for="action in visibleActions"
          :key="action.key"
          class="eam-btn small"
          :class="{ danger: action.key === 'dispose' }"
          type="button"
          :disabled="!action.allowed"
          :title="action.allowed ? action.description : action.reason"
          @click="emit('action', action.key)"
        >
          {{ action.label }}
        </button>
        <span v-if="!visibleActions.length" class="eam-muted" style="font-size: 11.5px;">
          当前角色仅可查看资产卡片
        </span>
      </div>
    </header>

    <section class="eam-value-panel" style="margin-bottom: 14px;">
      <div class="eam-value-cell">
        <span>购置原值</span>
        <strong>{{ currency(asset.originalValue) }}</strong>
      </div>
      <div class="eam-value-cell">
        <span>累计折旧</span>
        <strong>{{ currency(asset.accumulatedDepreciation) }}</strong>
      </div>
      <div class="eam-value-cell">
        <span>账面净值</span>
        <strong>{{ currency(asset.netValue) }}</strong>
        <div class="eam-progress" style="margin-top: 6px;">
          <div class="eam-progress-fill" :style="{ width: `${Math.max(2, netValueRatio * 100)}%` }"></div>
        </div>
        <span style="margin-top: 4px;">净值率 {{ percent(netValueRatio) }}</span>
      </div>
    </section>

    <div class="eam-detail-grid">
      <section class="eam-card">
        <header class="eam-card-head">
          <h2>基本信息</h2>
          <span class="eam-head-note">资产主数据</span>
        </header>
        <div class="eam-card-body">
          <dl class="eam-kv">
            <div class="eam-kv-item">
              <dt class="eam-kv-label">资产编号</dt>
              <dd class="eam-kv-value eam-cell-no">{{ asset.assetNo }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">规格型号</dt>
              <dd class="eam-kv-value">{{ asset.spec || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">品牌</dt>
              <dd class="eam-kv-value">{{ asset.brand || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">数量 / 单位</dt>
              <dd class="eam-kv-value">{{ integer(asset.quantity) }} {{ asset.unit || '台' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">供应商</dt>
              <dd class="eam-kv-value">{{ asset.supplier || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">购置日期</dt>
              <dd class="eam-kv-value">{{ dateText(asset.purchaseDate) }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">启用日期</dt>
              <dd class="eam-kv-value">{{ dateText(asset.startDate) }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">保修截止</dt>
              <dd class="eam-kv-value">{{ dateText(asset.warrantyEnd) }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">折旧方法</dt>
              <dd class="eam-kv-value">{{ DEPRECIATION_METHOD_LABELS[asset.method] || asset.method || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">折旧年限</dt>
              <dd class="eam-kv-value">{{ integer(asset.usefulLifeMonths) }} 个月 · 残值率 {{ percent(asset.residualRate) }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">月折旧额</dt>
              <dd class="eam-kv-value amount">{{ currency(asset.monthlyDepreciation) }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">预计净残值</dt>
              <dd class="eam-kv-value amount">{{ currency(asset.residualValue) }}</dd>
            </div>
          </dl>
        </div>
      </section>

      <section class="eam-card">
        <header class="eam-card-head">
          <h2>使用信息</h2>
          <span class="eam-head-note">责任人与存放位置</span>
        </header>
        <div class="eam-card-body">
          <dl class="eam-kv">
            <div class="eam-kv-item">
              <dt class="eam-kv-label">使用部门</dt>
              <dd class="eam-kv-value">{{ asset.departmentName || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">使用人</dt>
              <dd class="eam-kv-value">{{ asset.userName || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">员工编号</dt>
              <dd class="eam-kv-value eam-cell-no">{{ asset.userEmployeeNo || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">保管人</dt>
              <dd class="eam-kv-value">{{ asset.keeperName || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">存放地点</dt>
              <dd class="eam-kv-value">{{ asset.locationName || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">所属公司</dt>
              <dd class="eam-kv-value">{{ asset.company || '—' }}</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">已使用月数</dt>
              <dd class="eam-kv-value">{{ integer(asset.usedMonths) }} 个月</dd>
            </div>
            <div class="eam-kv-item">
              <dt class="eam-kv-label">剩余月数</dt>
              <dd class="eam-kv-value">{{ integer(asset.remainingMonths) }} 个月</dd>
            </div>
          </dl>
          <div class="eam-progress" style="margin-top: 14px;">
            <div class="eam-progress-fill" :style="{ width: `${Math.max(2, lifeRatio * 100)}%` }"></div>
          </div>
          <div class="eam-summary-line" style="padding: 6px 0 0;">
            <span>折旧进度 <strong>{{ percent(lifeRatio) }}</strong></span>
            <span>剩余可折旧 <strong class="eam-num">{{ currency(Math.max(0, asset.originalValue - asset.accumulatedDepreciation - asset.residualValue)) }}</strong></span>
          </div>
        </div>
      </section>
    </div>

    <section class="eam-card" style="margin-bottom: 14px;">
      <header class="eam-card-head">
        <h2>折旧明细</h2>
        <span class="eam-head-note">最近 6 个期间 · 月折旧额 {{ currency(asset.monthlyDepreciation) }}</span>
      </header>
      <div class="eam-card-body" style="padding: 0;">
        <div style="overflow-x: auto;">
          <table class="eam-table" aria-label="折旧明细">
            <thead>
              <tr>
                <th style="width: 110px;">会计期间</th>
                <th class="eam-cell-amount">本期折旧</th>
                <th class="eam-cell-amount">累计折旧</th>
                <th class="eam-cell-amount">账面净值</th>
                <th style="width: 90px;">状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in schedule" :key="row.period">
                <td class="eam-cell-no">{{ row.period }}</td>
                <td class="eam-cell-amount eam-num">{{ currency(row.amount) }}</td>
                <td class="eam-cell-amount eam-num">{{ currency(row.accumulated) }}</td>
                <td class="eam-cell-amount eam-num">{{ currency(row.netValue) }}</td>
                <td>
                  <span class="eam-badge" :class="row.status === 'POSTED' ? 'ok' : 'warn'">
                    {{ row.status === 'POSTED' ? '已计提' : '待计提' }}
                  </span>
                </td>
              </tr>
              <tr v-if="!schedule.length">
                <td colspan="5" class="eam-muted" style="text-align: center;">暂无折旧记录</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <div class="eam-detail-grid">
      <section class="eam-card">
        <header class="eam-card-head">
          <h2>变更时间线</h2>
          <span class="eam-head-note">{{ timeline.length }} 条记录</span>
        </header>
        <div class="eam-card-body">
          <div v-if="!timeline.length" class="eam-muted">暂无变更记录</div>
          <div v-else class="eam-timeline">
            <div v-for="item in timeline" :key="item.id" class="eam-timeline-item">
              <div class="eam-timeline-title">
                <span>{{ item.title }}</span>
                <time>{{ timelineTime(item.at) }}</time>
              </div>
              <p class="eam-timeline-detail">{{ item.operator }}<template v-if="item.detail"> · {{ item.detail }}</template></p>
            </div>
          </div>
        </div>
      </section>

      <section class="eam-card">
        <header class="eam-card-head">
          <h2>附件与备注</h2>
          <span class="eam-head-note">附件为占位，接口就绪后接入文件服务</span>
        </header>
        <div class="eam-card-body">
          <div v-if="!attachments.length" class="eam-muted">暂无附件</div>
          <div v-else class="eam-attach-list">
            <div v-for="item in attachments" :key="item.id" class="eam-attach">
              <span class="eam-attach-icon">{{ item.type || 'FILE' }}</span>
              <span class="eam-attach-name" :title="item.name">{{ item.name }}</span>
              <span class="eam-attach-size">{{ item.size }}</span>
            </div>
          </div>
          <p v-if="asset.remark" style="margin-top: 12px; font-size: 12px; color: #6d7f84;">
            备注：{{ asset.remark }}
          </p>
          <div class="eam-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>附件上传、下载与归档由文件服务承载，本期仅保留占位与元数据展示。</span>
          </div>
        </div>
      </section>
    </div>
  </template>
  <StatusState v-else state="empty" title="未找到该资产" description="资产可能已被删除或不属于当前租户。" />
</template>
