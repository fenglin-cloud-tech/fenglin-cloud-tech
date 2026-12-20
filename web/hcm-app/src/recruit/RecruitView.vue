<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import RequisitionList from './RequisitionList.vue'
import PipelineBoard from './PipelineBoard.vue'
import InterviewsView from './InterviewsView.vue'
import OfferApprovals from './OfferApprovals.vue'
import CandidateDetail from './CandidateDetail.vue'
import { RECRUIT_PERMISSIONS, RECRUIT_SECTIONS, requiredPermissionLabel } from './constants'
import { createPermissionSet } from '../permissions'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  initialSection: { type: String, default: '' },
  initialCandidateId: { type: String, default: '' },
  departments: { type: Array, default: () => [] },
  positions: { type: Array, default: () => [] }
})

const emit = defineEmits(['convert', 'changed'])

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(RECRUIT_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(RECRUIT_PERMISSIONS.WRITE))
const canApprove = computed(() => can.value.has(RECRUIT_PERMISSIONS.APPROVE))

const sections = RECRUIT_SECTIONS
const active = ref(sections.some(item => item.key === props.initialSection) ? props.initialSection : 'requisitions')
const reloadKey = ref(0)

const selectedCandidateId = ref(props.initialCandidateId || '')
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function refresh() {
  reloadKey.value += 1
}

function onChanged(message) {
  reloadKey.value += 1
  if (selectedCandidateId.value) {
    loadCandidate(selectedCandidateId.value)
  }
  if (message) {
    showToast(message)
  }
  emit('changed')
}

async function loadCandidate(id) {
  selectedCandidateId.value = id
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await props.client.candidate(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '候选人详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function openCandidate(id) {
  loadCandidate(id)
}

function onConvert(candidate) {
  emit('convert', candidate)
}

onMounted(() => {
  if (canRead.value && props.initialCandidateId) {
    active.value = 'pipeline'
    loadCandidate(props.initialCandidateId)
  }
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="hcm-recruit">
    <div v-if="!canRead" class="hcm-card hcm-denied">
      <h3>无招聘与人才访问权限</h3>
      <p class="hcm-muted">
        当前账号缺少 <code>{{ RECRUIT_PERMISSIONS.READ }}</code>
        权限，无法查看招聘需求、候选人与 Offer。请联系租户管理员在角色中授予
        「{{ requiredPermissionLabel(RECRUIT_PERMISSIONS.READ) }}」权限。
      </p>
    </div>

    <template v-else>
      <div class="hcm-module-head">
        <div>
          <h3>招聘与人才</h3>
          <p class="hcm-muted">
            从招聘需求到候选人管道、面试反馈、Offer 审批与转员工入职，全流程共用统一租户与登录态。
          </p>
        </div>
        <div class="hcm-module-actions">
          <span class="hcm-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可维护招聘' : '只读（缺少 hcm:recruit:write）' }}
          </span>
          <span class="hcm-badge" :class="canApprove ? 'tone-ok' : 'tone-warn'">
            {{ canApprove ? '可审批 Offer' : '不可审批（缺少 hcm:recruit:approve）' }}
          </span>
          <button class="hcm-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="hcm-subnav" aria-label="招聘与人才导航">
        <button
          v-for="item in sections"
          :key="item.key"
          class="hcm-subnav-item"
          :class="{ active: active === item.key }"
          type="button"
          @click="active = item.key"
        >
          {{ item.label }}
        </button>
      </nav>

      <RequisitionList
        v-if="active === 'requisitions'"
        :key="`req-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-approve="canApprove"
        :departments="departments"
        :positions="positions"
        @changed="onChanged"
        @open-candidate="openCandidate"
      />

      <PipelineBoard
        v-else-if="active === 'pipeline'"
        :key="`pipe-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
        @open-candidate="openCandidate"
      />

      <InterviewsView
        v-else-if="active === 'interviews'"
        :key="`int-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
        @open-candidate="openCandidate"
      />

      <OfferApprovals
        v-else-if="active === 'offers'"
        :key="`off-${reloadKey}`"
        :client="client"
        :can-approve="canApprove"
        :can-write="canWrite"
        @changed="onChanged"
        @open-candidate="openCandidate"
      />

      <CandidateDetail
        v-if="selectedCandidateId"
        :detail="detail"
        :loading="detailLoading"
        :error="detailError"
        :can-write="canWrite"
        :can-approve="canApprove"
        @close="selectedCandidateId = ''; detail = null"
        @retry="loadCandidate(selectedCandidateId)"
        @changed="onChanged"
        @convert="onConvert"
      />

      <p v-if="!canWrite" class="hcm-perm-hint">
        招聘需求新建、候选人流转、面试安排与转员工已禁用：缺少
        <code>hcm:recruit:write</code> 权限。
      </p>
      <p v-if="!canApprove" class="hcm-perm-hint">
        Offer 审批按钮已禁用：缺少 <code>hcm:recruit:approve</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
