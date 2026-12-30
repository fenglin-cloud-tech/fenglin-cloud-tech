<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import CoursesView from './CoursesView.vue'
import InstructorsView from './InstructorsView.vue'
import PlansView from './PlansView.vue'
import EnrollmentsView from './EnrollmentsView.vue'
import SessionsView from './SessionsView.vue'
import CheckinsView from './CheckinsView.vue'
import ExamsView from './ExamsView.vue'
import CertificatesView from './CertificatesView.vue'
import RecordsView from './RecordsView.vue'
import ComplianceView from './ComplianceView.vue'
import {
  TRAINING_PERMISSIONS,
  TRAINING_PERMISSION_LABELS,
  TRAINING_SECTIONS,
  requiredPermissionLabel
} from './constants'
import { createPermissionSet } from '../permissions'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(TRAINING_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(TRAINING_PERMISSIONS.WRITE))
const canApprove = computed(() => can.value.has(TRAINING_PERMISSIONS.APPROVE))
const canManage = computed(() => can.value.has(TRAINING_PERMISSIONS.MANAGE))

const sections = TRAINING_SECTIONS
const active = ref(sections.some(item => item.key === props.initialSection) ? props.initialSection : 'courses')
const reloadKey = ref(0)
const toast = ref('')
let toastTimer = null

function showToast(text) {
  if (!text) {
    return
  }
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function refresh() {
  reloadKey.value += 1
  showToast('已刷新培训与学习数据')
}

function onChanged(message) {
  showToast(message)
}

watch(() => props.initialSection, section => {
  if (sections.some(item => item.key === section)) {
    active.value = section
  }
})

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training">
    <div v-if="!canRead" class="hcm-card hcm-denied">
      <h3>无培训与学习访问权限</h3>
      <p class="hcm-muted">
        当前账号缺少 <code>{{ TRAINING_PERMISSIONS.READ }}</code>
        权限，无法查看课程、计划、报名与培训档案。请联系租户管理员在角色中授予「{{
          requiredPermissionLabel(TRAINING_PERMISSIONS.READ)
        }}」权限。
      </p>
    </div>

    <template v-else>
      <div class="hcm-module-head">
        <div>
          <h3>培训与学习</h3>
          <p class="hcm-muted">
            课程课件、讲师、计划预算、报名审批、班次签到、考试证书与合规完成率共用统一租户上下文，
            培训档案与学时自动沉淀到员工名下。
          </p>
        </div>
        <div class="hcm-module-actions">
          <span class="hcm-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可维护课程与排课' : '只读（缺少 hcm:training:write）' }}
          </span>
          <span class="hcm-badge" :class="canApprove ? 'tone-ok' : 'tone-warn'">
            {{ canApprove ? '可审批计划与报名' : '不可审批（缺少 hcm:training:publish）' }}
          </span>
          <span class="hcm-badge" :class="canManage ? 'tone-ok' : 'tone-warn'">
            {{ canManage ? '可发放证书与维护合规' : '不可管理证书（缺少 hcm:training:publish）' }}
          </span>
          <button class="hcm-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="hcm-subnav hcm-training-nav" aria-label="培训与学习导航">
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

      <CoursesView
        v-if="active === 'courses'"
        :key="`courses-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-publish="canApprove"
        @changed="onChanged"
      />
      <InstructorsView
        v-else-if="active === 'instructors'"
        :key="`instructors-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <PlansView
        v-else-if="active === 'plans'"
        :key="`plans-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-approve="canApprove"
        @changed="onChanged"
      />
      <EnrollmentsView
        v-else-if="active === 'enrollments'"
        :key="`enrollments-${reloadKey}`"
        :client="client"
        :can-approve="canApprove"
        @changed="onChanged"
      />
      <SessionsView
        v-else-if="active === 'sessions'"
        :key="`sessions-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <CheckinsView
        v-else-if="active === 'checkins'"
        :key="`checkins-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <ExamsView
        v-else-if="active === 'exams'"
        :key="`exams-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <CertificatesView
        v-else-if="active === 'certificates'"
        :key="`certificates-${reloadKey}`"
        :client="client"
        :can-manage="canManage"
        @changed="onChanged"
      />
      <RecordsView
        v-else-if="active === 'records'"
        :key="`records-${reloadKey}`"
        :client="client"
        @changed="onChanged"
      />
      <ComplianceView
        v-else-if="active === 'compliance'"
        :key="`compliance-${reloadKey}`"
        :client="client"
        :can-manage="canManage"
        @changed="onChanged"
      />

      <p v-if="!canWrite" class="hcm-perm-hint">
        课程、讲师、计划、班次与签到补录已禁用：缺少 <code>{{ TRAINING_PERMISSIONS.WRITE }}</code> 权限。
      </p>
      <p v-if="!canApprove" class="hcm-perm-hint">
        计划与报名审批已禁用：缺少 <code>{{ TRAINING_PERMISSIONS.APPROVE }}</code> 权限。
      </p>
      <p v-if="!canManage" class="hcm-perm-hint">
        证书续期、到期提醒与合规催办已禁用：缺少 <code>{{ TRAINING_PERMISSIONS.MANAGE }}</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
