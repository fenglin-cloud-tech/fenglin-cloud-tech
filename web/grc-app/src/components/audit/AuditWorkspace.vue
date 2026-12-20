<script setup>
import { computed, ref } from 'vue'
import SceneTabs from '../SceneTabs.vue'
import RiskMatrixView from './RiskMatrixView.vue'
import ControlView from './ControlView.vue'
import AuditPlanView from './AuditPlanView.vue'
import WorkpaperView from './WorkpaperView.vue'
import IssueView from './IssueView.vue'
import WhistleView from './WhistleView.vue'
import { AUDIT_SCENES } from '../../constants'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const VIEWS = {
  matrix: RiskMatrixView,
  controls: ControlView,
  plans: AuditPlanView,
  workpapers: WorkpaperView,
  issues: IssueView,
  whistleblowing: WhistleView
}

function readScene() {
  if (typeof window === 'undefined') {
    return ''
  }
  try {
    const scene = new URLSearchParams(window.location.search).get('scene') || ''
    return AUDIT_SCENES.some(item => item.key === scene) ? scene : ''
  } catch {
    return ''
  }
}

const active = ref(readScene() || 'matrix')
const activeScene = computed(() => AUDIT_SCENES.find(item => item.key === active.value) || AUDIT_SCENES[0])
const activeView = computed(() => VIEWS[active.value] || RiskMatrixView)
</script>

<template>
  <div>
    <SceneTabs :scenes="AUDIT_SCENES" :active="active" @change="active = $event" />
    <div class="grc-scene-head">
      <div>
        <h2>{{ activeScene.label }}</h2>
        <p>{{ activeScene.desc }}</p>
      </div>
      <span class="grc-tag">内控与审计 · 租户级隔离</span>
    </div>
    <component :is="activeView" :permission-set="props.permissionSet" />
  </div>
</template>
