<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { OFFER_STATUSES, offerStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canApprove: { type: Boolean, default: false },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed', 'open-candidate'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const statusFilter = ref('ALL')
const action = reactive({ open: false, offer: null, type: 'approve', comment: '' })
const actionError = ref('')
const busy = ref(false)
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.offers({ status: statusFilter.value })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || 'Offer 列表加载失败'
  } finally {
    data.loading = false
  }
}

function openAction(offer, type) {
  action.offer = offer
  action.type = type
  action.comment = ''
  actionError.value = ''
  action.open = true
}

async function submitAction() {
  if (action.type === 'reject' && !action.comment.trim()) {
    actionError.value = '驳回 Offer 时请填写原因'
    return
  }
  busy.value = true
  actionError.value = ''
  try {
    if (action.type === 'approve') {
      await props.client.approveOffer(action.offer.id, { comment: action.comment })
      flash('Offer 已审批通过，候选人进入待入职阶段')
    } else {
      await props.client.rejectOffer(action.offer.id, { comment: action.comment })
      flash('Offer 已驳回')
    }
    action.open = false
    await load()
    emit('changed')
  } catch (e) {
    actionError.value = e.message || 'Offer 审批失败'
  } finally {
    busy.value = false
  }
}

async function accept(offer) {
  busy.value = true
  try {
    await props.client.acceptOffer(offer.id, {})
    flash('已确认候选人接受 Offer')
    await load()
    emit('changed')
  } catch (e) {
    flash(e.message || '确认接受失败')
  } finally {
    busy.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-offers">
    <section class="hcm-kpi-row">
      <div class="hcm-kpi">
        <span>待审批</span>
        <b>{{ data.summary.pending || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已通过</span>
        <b>{{ data.summary.approved || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已驳回</span>
        <b>{{ data.summary.rejected || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>Offer 总数</span>
        <b>{{ data.items.length }}</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>Offer 状态</span>
          <select v-model="statusFilter" aria-label="按 Offer 状态筛选" @change="load">
            <option value="ALL">全部</option>
            <option v-for="item in OFFER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <p v-if="!canApprove" class="hcm-perm-hint">Offer 审批已禁用：缺少 <code>hcm:recruit:approve</code> 权限。</p>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载 Offer…" />
    <StatusState v-else-if="data.error" state="error" title="Offer 列表加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无 Offer" description="候选人通过面试后可在候选人详情中发起 Offer 审批。" />

    <div v-else class="hcm-offer-list">
      <article v-for="offer in data.items" :key="offer.id" class="hcm-card hcm-offer-card">
        <header class="hcm-offer-head">
          <div>
            <h4>{{ offer.candidateName }} · {{ offer.requisitionTitle }}</h4>
            <p class="hcm-muted">
              {{ offer.departmentName }} · {{ offer.level }} · {{ offer.salary }} · 预计入职 {{ offer.expectedOnboardDate }}
            </p>
          </div>
          <span class="hcm-badge" :class="`tone-${offerStatusMeta(offer.status).tone}`">{{ offerStatusMeta(offer.status).label }}</span>
        </header>

        <div class="hcm-offer-meta">
          <span>发起人：{{ offer.createdBy }}</span>
          <span>发起时间：{{ offer.createdAt }}</span>
          <span>审批人：{{ offer.approver || '待审批' }}</span>
          <span v-if="offer.approvedAt">审批时间：{{ offer.approvedAt }}</span>
        </div>

        <ol class="hcm-trail">
          <li v-for="(step, index) in offer.trail" :key="index">
            <b>{{ step.action }}</b>
            <span class="hcm-muted">{{ step.at }} · {{ step.operator }}</span>
            <p v-if="step.comment" class="hcm-muted">{{ step.comment }}</p>
          </li>
        </ol>

        <div class="hcm-offer-actions">
          <button class="hcm-btn small ghost" type="button" @click="emit('open-candidate', offer.candidateId)">候选人详情</button>
          <template v-if="offer.status === 'PENDING_APPROVAL'">
            <button class="hcm-btn small primary" type="button" :disabled="!canApprove" @click="openAction(offer, 'approve')">审批通过</button>
            <button class="hcm-btn small danger ghost" type="button" :disabled="!canApprove" @click="openAction(offer, 'reject')">驳回</button>
          </template>
          <button
            v-if="offer.status === 'APPROVED'"
            class="hcm-btn small"
            type="button"
            :disabled="!canWrite || busy"
            @click="accept(offer)"
          >
            确认候选人接受
          </button>
        </div>
      </article>
    </div>

    <div v-if="action.open" class="hcm-mask" @click.self="action.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" :aria-label="action.type === 'approve' ? '审批 Offer' : '驳回 Offer'">
        <div class="hcm-modal-head">
          <div>
            <h3>{{ action.type === 'approve' ? '审批 Offer' : '驳回 Offer' }}</h3>
            <p class="hcm-modal-sub hcm-muted">
              {{ action.offer?.candidateName }} · {{ action.offer?.requisitionTitle }} · {{ action.offer?.salary }}
            </p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="action.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <label class="hcm-field">
            <span>{{ action.type === 'approve' ? '审批意见' : '驳回原因 *' }}</span>
            <textarea v-model="action.comment" rows="3" :placeholder="action.type === 'approve' ? '可填写薪酬、职级或入职安排说明' : '请说明驳回原因'"></textarea>
          </label>
          <p v-if="actionError" class="hcm-form-error">{{ actionError }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="action.open = false">取消</button>
          <button class="hcm-btn" :class="action.type === 'approve' ? 'primary' : 'danger'" type="button" :disabled="busy" @click="submitAction">
            {{ action.type === 'approve' ? '确认通过' : '确认驳回' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
