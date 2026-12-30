<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { createPermissionSet } from '../permissions'
import { CONSOLIDATION_PERMISSIONS, CONSOLIDATION_SECTIONS } from './constants'
import ConsolidationStructure from './ConsolidationStructure.vue'
import IntercompanyView from './IntercompanyView.vue'
import EliminationView from './EliminationView.vue'
import ConsolidatedStatements from './ConsolidatedStatements.vue'
import DisclosureView from './DisclosureView.vue'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  userName: { type: String, default: '' },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(CONSOLIDATION_PERMISSIONS.READ))
const canWrite = computed(() => can.value.has(CONSOLIDATION_PERMISSIONS.WRITE))
const canApprove = computed(() => can.value.has(CONSOLIDATION_PERMISSIONS.APPROVE))

const sections = CONSOLIDATION_SECTIONS
const active = ref(sections.some(item => item.key === props.initialSection) ? props.initialSection : 'structure')
const reloadKey = ref(0)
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
  if (message) {
    showToast(message)
  }
}

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party">
    <div v-if="!canRead" class="fin-card fin-denied">
      <h3>无集团合并访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>{{ CONSOLIDATION_PERMISSIONS.READ }}</code> 权限，无法查看合并架构、内部交易对账、抵消分录、合并三表与多口径披露。
        请联系租户管理员在角色中授予「查看集团合并」权限。
      </p>
    </div>

    <template v-else>
      <div class="fin-module-head">
        <div>
          <h3>集团合并</h3>
          <p class="fin-muted">
            合并架构与持股比例、内部交易对账、抵消分录编制与过账、合并三表与多口径披露，
            共用同一租户与登录态，抵消过账受审批分离约束。
          </p>
        </div>
        <div class="fin-module-actions">
          <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
            {{ canWrite ? '可对账与编制抵消' : '只读（缺少 fin:consolidation:write）' }}
          </span>
          <span class="fin-badge" :class="canApprove ? 'tone-ok' : 'tone-warn'">
            {{ canApprove ? '可过账抵消分录' : '不可过账（缺少 fin:consolidation:run）' }}
          </span>
          <button class="fin-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="fin-subnav" aria-label="集团合并导航">
        <button
          v-for="item in sections"
          :key="item.key"
          class="fin-subnav-item"
          :class="{ active: active === item.key }"
          type="button"
          @click="active = item.key"
        >
          {{ item.label }}
        </button>
      </nav>

      <ConsolidationStructure
        v-if="active === 'structure'"
        :key="`consol-structure-${reloadKey}`"
        :client="client"
      />
      <IntercompanyView
        v-else-if="active === 'intercompany'"
        :key="`consol-ic-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        @changed="onChanged"
      />
      <EliminationView
        v-else-if="active === 'eliminations'"
        :key="`consol-el-${reloadKey}`"
        :client="client"
        :can-write="canWrite"
        :can-approve="canApprove"
        :user-name="userName"
        @changed="onChanged"
      />
      <ConsolidatedStatements
        v-else-if="active === 'statements'"
        :key="`consol-st-${reloadKey}`"
        :client="client"
      />
      <DisclosureView
        v-else-if="active === 'disclosure'"
        :key="`consol-dc-${reloadKey}`"
        :client="client"
      />

      <p v-if="!canWrite" class="fin-perm-hint">
        内部交易对账与抵消分录编制已禁用：缺少 <code>fin:consolidation:write</code> 权限。
      </p>
      <p v-if="!canApprove" class="fin-perm-hint">
        抵消分录过账已隐藏：缺少 <code>fin:consolidation:run</code> 权限。
      </p>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
