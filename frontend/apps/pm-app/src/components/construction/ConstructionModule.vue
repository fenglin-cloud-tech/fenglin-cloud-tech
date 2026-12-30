<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import WbsProgressView from './WbsProgressView.vue'
import BoqView from './BoqView.vue'
import MeasurementView from './MeasurementView.vue'
import SubcontractView from './SubcontractView.vue'
import StatusState from '../StatusState.vue'
import { PM_PERMISSIONS } from '../../constants'
import { compactCurrency } from '../../format'

const props = defineProps({
  sub: { type: String, default: 'wbs' },
  permissionSet: { type: Object, required: true },
  projectOptions: { type: Array, default: () => [] },
  initialProjectId: { type: String, default: '' }
})

const emit = defineEmits(['select-project'])

const activeProjectId = ref('')

const activeProject = computed(() =>
  props.projectOptions.find(item => item.id === activeProjectId.value) || null)

const canWbsWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.TASK_WRITE))
const canProjectWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.PROJECT_WRITE))
const canCostWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.COST_WRITE))

function ensureSelection() {
  if (activeProjectId.value
    && props.projectOptions.some(item => item.id === activeProjectId.value)) {
    return
  }
  const preferred = props.projectOptions.find(item => item.status === 'ACTIVE')
    || props.projectOptions[0]
  activeProjectId.value = props.initialProjectId
    && props.projectOptions.some(item => item.id === props.initialProjectId)
    ? props.initialProjectId
    : (preferred?.id || '')
}

function selectProject(id) {
  activeProjectId.value = id
  emit('select-project', id)
}

watch(() => props.projectOptions, ensureSelection, { deep: false })
onMounted(ensureSelection)
</script>

<template>
  <section class="pm-stack">
    <div class="pm-project-picker">
      <label class="pm-field">
        <span class="pm-field-label">当前项目</span>
        <select
          class="pm-select"
          :value="activeProjectId"
          aria-label="施工计量项目"
          @change="selectProject($event.target.value)"
        >
          <option v-for="item in projectOptions" :key="item.id" :value="item.id">
            {{ item.no }} · {{ item.name }}
          </option>
        </select>
      </label>
      <span v-if="activeProject" class="pm-muted" style="font-size: 11.5px;">
        {{ activeProject.customer || '内部项目' }} · {{ activeProject.manager }} ·
        合同 {{ compactCurrency(activeProject.contractAmount) }}
      </span>
      <span v-if="!projectOptions.length" class="pm-muted" style="font-size: 11.5px;">
        当前角色没有可访问项目，无法进入施工计量
      </span>
    </div>

    <StatusState
      v-if="!activeProject"
      state="empty"
      title="暂无可计量项目"
      description="施工计量按项目隔离，请先在项目台账建立项目并授予项目读取权限。"
    />

    <template v-else>
      <WbsProgressView
        v-if="sub === 'wbs'"
        :key="`wbs-${activeProject.id}`"
        :project="activeProject"
        :can-write="canWbsWrite"
        :permission-set="permissionSet"
      />
      <BoqView
        v-else-if="sub === 'boq'"
        :key="`boq-${activeProject.id}`"
        :project="activeProject"
        :can-write="canProjectWrite"
        :permission-set="permissionSet"
      />
      <MeasurementView
        v-else-if="sub === 'measure'"
        :key="`measure-${activeProject.id}`"
        :project="activeProject"
        :can-write="canProjectWrite"
        :permission-set="permissionSet"
      />
      <SubcontractView
        v-else
        :key="`subcontract-${activeProject.id}`"
        :project="activeProject"
        :can-write="canCostWrite"
        :permission-set="permissionSet"
      />
    </template>
  </section>
</template>
