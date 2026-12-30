<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import AttendanceHome from './AttendanceHome.vue'
import AttendanceMine from './AttendanceMine.vue'
import AttendanceRequests from './AttendanceRequests.vue'
import AttendanceExceptions from './AttendanceExceptions.vue'
import AttendanceTeam from './AttendanceTeam.vue'
import AttendanceAdmin from './AttendanceAdmin.vue'
import { ATT_PERMISSIONS, ATT_SECTIONS, SCOPE_LABELS } from './constants'
import { createPermissionSet, resolveAttendanceScope } from '../permissions'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  meta: { type: Object, default: null },
  initialSection: { type: String, default: '' }
})

const can = computed(() => createPermissionSet(props.permissions))
const canRead = computed(() => can.value.has(ATT_PERMISSIONS.READ))
const canClock = computed(() => can.value.has(ATT_PERMISSIONS.CLOCK))
const canApprove = computed(() => can.value.has(ATT_PERMISSIONS.LEAVE_APPROVE))
const canSchedule = computed(() => can.value.has(ATT_PERMISSIONS.SCHEDULE_WRITE))
const canClose = computed(() => can.value.has(ATT_PERMISSIONS.SUMMARY_CLOSE))
const scope = computed(() => resolveAttendanceScope(props.permissions))
const scopeLabel = computed(() => SCOPE_LABELS[scope.value] || SCOPE_LABELS.employee)

const sections = computed(() =>
  ATT_SECTIONS.filter(item => {
    if (!item.permission) {
      return true
    }
    const list = Array.isArray(item.permission) ? item.permission : [item.permission]
    return list.some(permission => can.value.has(permission))
  })
)

const reloadKey = ref(0)
const active = ref(sections.value.some(item => item.key === props.initialSection) ? props.initialSection : 'home')

watch(sections, list => {
  if (!list.some(item => item.key === active.value)) {
    active.value = list[0]?.key || 'home'
  }
})

function refresh() {
  reloadKey.value += 1
}

onMounted(() => {
  if (!sections.value.some(item => item.key === active.value)) {
    active.value = sections.value[0]?.key || 'home'
  }
})
</script>

<template>
  <div class="att-view">
    <div v-if="!canRead" class="hcm-card hcm-denied">
      <h3>无考勤与排班访问权限</h3>
      <p class="hcm-muted">
        当前账号缺少 <code>att:read</code> 权限，无法查看考勤数据。请联系租户管理员在角色中授予考勤权限。
      </p>
    </div>

    <template v-else>
      <div class="att-head">
        <div>
          <h3>考勤与排班</h3>
          <p class="hcm-muted">
            打卡、请假加班、异常申诉与排班月结共用统一登录态与租户上下文；考勤数据按角色范围展示。
          </p>
        </div>
        <div class="att-head-right">
          <span class="hcm-badge tone-info">{{ scopeLabel }}</span>
          <button class="hcm-btn small" type="button" @click="refresh">刷新</button>
        </div>
      </div>

      <nav class="att-nav" aria-label="考勤与排班导航">
        <button
          v-for="item in sections"
          :key="item.key"
          class="att-nav-item"
          :class="{ active: active === item.key }"
          type="button"
          @click="active = item.key"
        >
          {{ item.label }}
        </button>
      </nav>

      <div class="att-body">
        <AttendanceHome
          v-if="active === 'home'"
          :key="`home-${reloadKey}`"
          :client="client"
          :can-clock="canClock"
          @navigate="active = $event"
        />
        <AttendanceMine v-else-if="active === 'mine'" :key="`mine-${reloadKey}`" :client="client" />
        <AttendanceRequests
          v-else-if="active === 'requests'"
          :key="`requests-${reloadKey}`"
          :client="client"
          :meta="meta"
          :mine="scope === 'employee'"
        />
        <AttendanceExceptions
          v-else-if="active === 'exceptions'"
          :key="`exceptions-${reloadKey}`"
          :client="client"
          :can-appeal="canClock"
          :can-resolve="canApprove"
          :mine="scope === 'employee'"
        />
        <AttendanceTeam
          v-else-if="active === 'team'"
          :key="`team-${reloadKey}`"
          :client="client"
          :can-approve="canApprove"
        />
        <AttendanceAdmin
          v-else-if="active === 'admin'"
          :key="`admin-${reloadKey}`"
          :client="client"
          :meta="meta"
          :can-schedule="canSchedule"
          :can-close="canClose"
        />
      </div>
    </template>
  </div>
</template>
