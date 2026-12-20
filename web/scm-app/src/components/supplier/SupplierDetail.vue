<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { EVALUATION_DIMENSIONS } from '../../constants'
import { amount, compactCurrency, currency, dateText, percent, timeText } from '../../format'
import { supplierActionStates } from '../../permissions'

const props = defineProps({
  supplier: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'back',
  'retry',
  'submit',
  'review',
  'freeze',
  'unfreeze',
  'blacklist',
  'evaluate',
  'edit'
])

const states = computed(() => supplierActionStates(props.supplier || {}, { permissionSet: props.permissionSet }))

const blockedReasons = computed(() => Object.values(states.value)
  .filter(item => item.visible && !item.allowed && item.reason)
  .map(item => item.reason))

const performance = computed(() => props.supplier?.performance || { dimensions: {} })
const evaluations = computed(() => props.supplier?.evaluations || [])

const QUALIFICATION_STATUS = {
  VALID: { label: '有效', tone: 'ok' },
  EXPIRING: { label: '临期', tone: 'warn' },
  EXPIRED: { label: '已过期', tone: 'danger' }
}

function qualificationMeta(status) {
  return QUALIFICATION_STATUS[status] || { label: status || '—', tone: 'gray' }
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载供应商详情…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="供应商详情加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <div v-else-if="supplier" class="scm-detail">
    <div class="scm-back-line">
      <button class="scm-btn small ghost" type="button" @click="emit('back')">← 返回供应商列表</button>
      <span>供应商档案 / {{ supplier.code }}</span>
      <span class="scm-muted">更新于 {{ timeText(supplier.updatedAt) }}</span>
    </div>

    <div class="scm-detail-hero">
      <div>
        <div class="scm-detail-title">
          <h2>{{ supplier.name }}</h2>
          <StatusBadge kind="supplier" :value="supplier.status" />
          <StatusBadge kind="grade" :value="supplier.grade" />
          <StatusBadge kind="category" :value="supplier.category" />
        </div>
        <div class="scm-hero-meta">
          <span class="scm-cell-no">{{ supplier.code }}</span>
          <span>采购员 {{ supplier.buyer || '—' }}</span>
          <span>付款条件 {{ supplier.paymentTerm || '—' }}</span>
          <span>合作起始 {{ dateText(supplier.createdAt) }}</span>
          <span v-for="tag in supplier.tags || []" :key="tag" class="scm-tag">{{ tag }}</span>
        </div>
      </div>
      <div class="scm-hero-score">
        <span>绩效评分 · {{ supplier.performance?.period || '—' }}</span>
        <strong>{{ supplier.performance?.score ? supplier.performance.score.toFixed(1) : '—' }}</strong>
        <em>评级 {{ supplier.performance?.level || '—' }} · 年度采购 {{ compactCurrency(supplier.metrics?.amountYtd) }}</em>
      </div>
    </div>

    <div class="scm-detail-toolbar">
      <button
        v-if="states.submit.visible"
        class="scm-btn"
        type="button"
        :disabled="!states.submit.allowed"
        :title="states.submit.reason"
        @click="emit('submit')"
      >
        提交准入审核
      </button>
      <button
        v-if="states.review.visible"
        class="scm-btn primary"
        type="button"
        :disabled="!states.review.allowed"
        :title="states.review.reason"
        @click="emit('review')"
      >
        办理准入审核
      </button>
      <button
        v-if="states.evaluate.visible"
        class="scm-btn"
        type="button"
        :disabled="!states.evaluate.allowed"
        :title="states.evaluate.reason"
        @click="emit('evaluate')"
      >
        发起绩效评估
      </button>
      <button
        v-if="states.freeze.visible"
        class="scm-btn"
        type="button"
        :disabled="!states.freeze.allowed"
        :title="states.freeze.reason"
        @click="emit('freeze')"
      >
        冻结供应商
      </button>
      <button
        v-if="states.unfreeze.visible"
        class="scm-btn"
        type="button"
        :disabled="!states.unfreeze.allowed"
        :title="states.unfreeze.reason"
        @click="emit('unfreeze')"
      >
        解除冻结
      </button>
      <button
        v-if="states.blacklist.visible"
        class="scm-btn danger"
        type="button"
        :disabled="!states.blacklist.allowed"
        :title="states.blacklist.reason"
        @click="emit('blacklist')"
      >
        加入黑名单
      </button>
      <button
        v-if="permissionSet?.has('scm:supplier:write')"
        class="scm-btn"
        type="button"
        @click="emit('edit')"
      >
        编辑档案
      </button>
      <span class="scm-toolbar-note">档案版本 v3 · 租户隔离</span>
    </div>

    <p v-if="blockedReasons.length" class="scm-action-hint">
      部分操作暂不可用：{{ blockedReasons.join('；') }}
    </p>

    <PermissionNote
      :notes="permissionNotes"
      title="档案操作权限受限"
      description="当前角色只能查看该供应商，以下操作入口已隐藏："
    />

    <div v-if="supplier.frozen || supplier.blacklist" class="scm-risk-banner">
      <strong>{{ supplier.status === 'BLACKLIST' ? '黑名单' : '冻结' }}原因</strong>
      <span>{{ (supplier.blacklist || supplier.frozen).reason }}</span>
      <em>{{ (supplier.blacklist || supplier.frozen).operator }} · {{ timeText((supplier.blacklist || supplier.frozen).at) }}</em>
    </div>

    <div class="scm-detail-grid">
      <section class="scm-card">
        <div class="scm-card-head">
          <h3>工商与基本信息</h3>
          <span class="scm-head-note">统一社会信用代码校验通过</span>
        </div>
        <div class="scm-card-body">
          <dl class="scm-kv">
            <div class="scm-kv-item"><dt class="scm-kv-label">供应商全称</dt><dd class="scm-kv-value">{{ supplier.name }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">简称</dt><dd class="scm-kv-value">{{ supplier.shortName || '—' }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">统一社会信用代码</dt><dd class="scm-kv-value scm-num">{{ supplier.taxNo || '—' }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">成立日期</dt><dd class="scm-kv-value">{{ dateText(supplier.establishedAt) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">注册资本</dt><dd class="scm-kv-value scm-num">{{ currency(supplier.registeredCapital) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">官网</dt><dd class="scm-kv-value">{{ supplier.website || '—' }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">注册地址</dt><dd class="scm-kv-value">{{ supplier.address || '—' }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ supplier.remark || '—' }}</dd></div>
          </dl>
        </div>
      </section>

      <section class="scm-card">
        <div class="scm-card-head">
          <h3>联系人与银行账户</h3>
          <span class="scm-head-note">付款前需完成账户核验</span>
        </div>
        <div class="scm-card-body">
          <div class="scm-contact-block">
            <div>
              <span class="scm-kv-label">主要联系人</span>
              <strong>{{ supplier.contact?.name || '—' }}</strong>
              <em>{{ supplier.contact?.title || '—' }}</em>
            </div>
            <div>
              <span class="scm-kv-label">电话 / 邮箱</span>
              <strong class="scm-num">{{ supplier.contact?.phone || '—' }}</strong>
              <em>{{ supplier.contact?.email || '—' }}</em>
            </div>
          </div>
          <dl class="scm-kv" style="margin-top: 12px;">
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">开户名称</dt><dd class="scm-kv-value">{{ supplier.bank?.accountName || '—' }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">开户银行</dt><dd class="scm-kv-value">{{ supplier.bank?.bankName || '—' }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">银行账号</dt><dd class="scm-kv-value scm-num">{{ supplier.bank?.accountNo || '—' }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">付款条件</dt><dd class="scm-kv-value">{{ supplier.paymentTerm || '—' }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">币种</dt><dd class="scm-kv-value">{{ supplier.currency || 'CNY' }}</dd></div>
          </dl>
        </div>
      </section>
    </div>

    <div class="scm-detail-grid">
      <section class="scm-card">
        <div class="scm-card-head">
          <h3>准入与风控</h3>
          <StatusBadge kind="supplier" :value="supplier.status" />
        </div>
        <div class="scm-card-body">
          <dl class="scm-kv">
            <div class="scm-kv-item"><dt class="scm-kv-label">准入轮次</dt><dd class="scm-kv-value">第 {{ supplier.admission?.round || 1 }} 轮</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">提交时间</dt><dd class="scm-kv-value">{{ timeText(supplier.admission?.submittedAt) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">审核人</dt><dd class="scm-kv-value">{{ supplier.admission?.reviewer || '—' }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">审核时间</dt><dd class="scm-kv-value">{{ timeText(supplier.admission?.reviewedAt) }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">审核意见</dt><dd class="scm-kv-value">{{ supplier.admission?.comment || '—' }}</dd></div>
          </dl>
          <div class="scm-metric-grid">
            <div><span>准时交付率</span><strong>{{ percent(supplier.metrics?.onTimeRate) }}</strong></div>
            <div><span>来料不良率</span><strong>{{ percent(supplier.metrics?.defectRate) }}</strong></div>
            <div><span>平均交期</span><strong>{{ supplier.metrics?.avgLeadTimeDays || 0 }} 天</strong></div>
            <div><span>累计订单</span><strong>{{ supplier.metrics?.orderCount || 0 }} 单</strong></div>
          </div>
        </div>
      </section>

      <section class="scm-card">
        <div class="scm-card-head">
          <h3>绩效评估评分与评级</h3>
          <span class="scm-head-note">{{ performance.period || '—' }}</span>
        </div>
        <div class="scm-card-body">
          <div class="scm-score-head">
            <strong>{{ performance.score ? performance.score.toFixed(1) : '—' }}</strong>
            <StatusBadge kind="level" :value="performance.level || 'C'" />
            <span class="scm-muted">评估人 {{ performance.evaluator || '—' }} · {{ dateText(performance.evaluatedAt) }}</span>
          </div>
          <div class="scm-dimension-list">
            <div v-for="dimension in EVALUATION_DIMENSIONS" :key="dimension.key" class="scm-dimension">
              <span>{{ dimension.label }} <em>{{ Math.round(dimension.weight * 100) }}%</em></span>
              <div class="scm-progress"><i :style="{ width: `${performance.dimensions?.[dimension.key] || 0}%` }"></i></div>
              <strong class="scm-num">{{ performance.dimensions?.[dimension.key] || 0 }}</strong>
            </div>
          </div>
        </div>
      </section>
    </div>

    <section class="scm-card">
      <div class="scm-card-head">
        <h3>资质附件元数据</h3>
        <span class="scm-head-note">仅登记文件元数据，原件存放于租户文件服务</span>
      </div>
      <div class="scm-card-body" style="padding: 0;">
        <div v-if="!(supplier.qualifications || []).length" class="scm-empty-inline">
          尚未登记资质附件，提交准入前需至少上传营业执照元数据。
        </div>
        <table v-else class="scm-mini-table">
          <thead>
            <tr>
              <th>资质名称</th>
              <th>类型</th>
              <th>有效期</th>
              <th>文件</th>
              <th>大小</th>
              <th>状态</th>
              <th>上传</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in supplier.qualifications" :key="item.id">
              <td><strong>{{ item.name }}</strong></td>
              <td>{{ item.type }}</td>
              <td class="scm-num">{{ dateText(item.issuedAt) }} ~ {{ dateText(item.expireAt) }}</td>
              <td class="scm-cell-no">{{ item.fileName || '—' }}</td>
              <td>{{ item.fileSize || '—' }}</td>
              <td><span class="scm-badge" :class="qualificationMeta(item.status).tone">{{ qualificationMeta(item.status).label }}</span></td>
              <td class="scm-muted">{{ item.uploadedBy }} · {{ dateText(item.uploadedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section class="scm-card">
      <div class="scm-card-head">
        <h3>绩效评估记录</h3>
        <span class="scm-head-note">共 {{ evaluations.length }} 次</span>
      </div>
      <div class="scm-card-body">
        <div v-if="!evaluations.length" class="scm-empty-inline">暂无历史评估记录。</div>
        <div v-else class="scm-timeline">
          <article v-for="item in evaluations" :key="item.id" class="scm-timeline-item">
            <div class="scm-timeline-head">
              <strong>{{ item.period }}</strong>
              <StatusBadge kind="level" :value="item.level" />
              <span class="scm-num">{{ Number(item.score).toFixed(1) }} 分</span>
              <time>{{ timeText(item.evaluatedAt) }}</time>
            </div>
            <p class="scm-timeline-detail">
              质量 {{ item.quality }} · 交付 {{ item.delivery }} · 价格 {{ item.price }} · 服务 {{ item.service }}
              · 评估人 {{ item.evaluator }}
            </p>
            <p v-if="item.comment" class="scm-timeline-comment">{{ item.comment }}</p>
          </article>
        </div>
      </div>
    </section>

    <p class="scm-list-foot scm-muted">
      年度采购额 {{ amount(supplier.metrics?.amountYtd) }} CNY · 最近下单 {{ dateText(supplier.metrics?.lastOrderAt) }}
    </p>
  </div>
</template>
