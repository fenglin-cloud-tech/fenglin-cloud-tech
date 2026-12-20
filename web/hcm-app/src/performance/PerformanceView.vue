<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import CycleList from './CycleList.vue'
import GoalsView from './GoalsView.vue'
import ReviewForm from './ReviewForm.vue'
import CalibrationView from './CalibrationView.vue'
import { PERF_PERMISSIONS, PERF_SECTIONS, SCOPES, requiredPermissionLabel } from './constants'
import { createPermissionSet } from '../permissions'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  initialSection: { type: String, default: '' },
  initialCycleId: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(PERF_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(PERF_PERMISSIONS.WRITE))
const canClose = computed(() => can.value.has(PERF_PERMISSIONS.CLOSE))

const sections = PERF_SECTIONS
const active = ref(sections.some(item => item.key === props.initialSection) ? props.initialSection : 'cycles')
const initialScope = typeof window === 'undefined'
  ? 'PERSONAL'
  : (new URLSearchParams(window.location.search).get('scope') || 'PERSONAL').toUpperCase()
const scope = ref(initialScope === 'TEAM' ? 'TEAM' : 'PERSONAL')
const cycleId = ref(props.initialCycleId || '')
const cycles = ref([])
const loadingCycles = ref(true)

const toast = ref('')
let toastTimer = null

const currentCycle = computed(() => cycles.value.find(item => item.id === cycleId.value) || null)
const cycleLabel = computed(() => currentCycle.value?.name || '全部周期')

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function loadCycles() {
  loadingCycles.value = true
  try {
    const data = await props.client.perfCycles({})
    cycles.value = data?.items || []
    if (!cycleId.value || !cycles.value.some(item => item.id === cycleId.value)) {
      cycleId.value = cycles.value.find(item => item.status === 'CALIBRATION')?.id
        || cycles.value.find(item => item.status === 'IN_PROGRESS')?.id
        || cycles.value[0]?.id
        || ''
    }
  } catch (e) {
    showToast(e.message || '绩效周期加载失败')
  } finally {
    loadingCycles.value = false
  }
}

function onCycleSelect(id) {
  cycleId.value = id
  active.value = 'goals'
}

function onChanged(message) {
  if (message) {
    showToast(message)
  }
}

onMounted(loadCycles)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-performance">
    <div v-if="!canRead" class="hcm-card hcm-denied">
      <h3>无绩效与目标访问权限</h3>
      <p class="hcm-muted">
        当前账号缺少 <code>{{ PERF_PERMISSIONS.READ }}</code>
        权限，无法查看绩效周期、目标与评价。请联系租户管理员在角色中授予
        「{{ requiredPermissionLabel(PERF_PERMISSIONS.READ) }}」权限。
      </p>
    </div>

    <template v-else>
      <div class="hcm-module-head">
        <div>
          <h3>绩效与目标</h3>
          <p class="hcm-muted">
            绩效周期、OKR 过程跟踪、自评 / 上级评 / 互评与校准结果共用统一租户上下文，按数据范围展示团队或个人视图。
          </p>
        </div>
        <div class="hcm-module-actions">
          <div class="hcm-scope-switch" role="group" aria-label="切换个人或团队视图">
            <button
              v-for="item in SCOPES"
              :key="item.value"
              type="button"
              :class="{ active: scope === item.value }"
              @click="scope = item.value"
            >
              {{ item.label }}
            </button>
          </div>
          <span class="hcm-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可编辑目标与评价' : '只读（缺少 hcm:perf:write）' }}
          </span>
          <span class="hcm-badge" :class="canClose ? 'tone-ok' : 'tone-warn'">
            {{ canClose ? '可校准与关闭周期' : '不可关闭周期（缺少 hcm:perf:close）' }}
          </span>
        </div>
      </div>

      <nav class="hcm-subnav" aria-label="绩效与目标导航">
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
        <span class="hcm-subnav-note hcm-muted">
          当前周期：{{ cycleLabel }}
          <template v-if="!loadingCycles && !cycleId">（暂无周期）</template>
        </span>
      </nav>

      <CycleList
        v-if="active === 'cycles'"
        :client="client"
        :can-close="canClose"
        @select-cycle="onCycleSelect"
        @changed="onChanged"
      />

      <GoalsView
        v-else-if="active === 'goals'"
        :client="client"
        :cycle-id="cycleId"
        :cycles="cycles"
        :scope="scope"
        :can-write="canWrite"
        @changed="onChanged"
        @cycle-change="cycleId = $event"
      />

      <ReviewForm
        v-else-if="active === 'reviews'"
        :client="client"
        :cycle-id="cycleId"
        :cycles="cycles"
        :scope="scope"
        :can-write="canWrite"
        @changed="onChanged"
        @cycle-change="cycleId = $event"
      />

      <CalibrationView
        v-else-if="active === 'calibration'"
        :client="client"
        :cycle-id="cycleId"
        :cycles="cycles"
        :scope="scope"
        :can-write="canWrite"
        :can-close="canClose"
        @changed="onChanged"
        @cycle-change="cycleId = $event"
      />

      <p v-if="!canWrite" class="hcm-perm-hint">
        目标编辑、评价提交与校准调整已禁用：缺少 <code>hcm:perf:write</code> 权限。
      </p>
      <p v-if="!canClose" class="hcm-perm-hint">
        周期关闭与结果发布已禁用：缺少 <code>hcm:perf:close</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
