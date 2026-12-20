<script setup>
import { computed, ref } from 'vue'
import SceneTabs from '../SceneTabs.vue'
import LegalCaseView from './LegalCaseView.vue'
import LawyerView from './LawyerView.vue'
import ConsultationView from './ConsultationView.vue'
import IpAssetView from './IpAssetView.vue'
import LegalRiskView from './LegalRiskView.vue'
import LegalFeeView from './LegalFeeView.vue'
import { LEGAL_SCENES } from '../../constants'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const VIEWS = {
  cases: LegalCaseView,
  lawyers: LawyerView,
  consultations: ConsultationView,
  ip: IpAssetView,
  risks: LegalRiskView,
  fees: LegalFeeView
}

function readScene() {
  if (typeof window === 'undefined') {
    return ''
  }
  try {
    const scene = new URLSearchParams(window.location.search).get('scene') || ''
    return LEGAL_SCENES.some(item => item.key === scene) ? scene : ''
  } catch {
    return ''
  }
}

const active = ref(readScene() || 'cases')
const activeScene = computed(() => LEGAL_SCENES.find(item => item.key === active.value) || LEGAL_SCENES[0])
const activeView = computed(() => VIEWS[active.value] || LegalCaseView)
</script>

<template>
  <div>
    <SceneTabs :scenes="LEGAL_SCENES" :active="active" @change="active = $event" />
    <div class="grc-scene-head">
      <div>
        <h2>{{ activeScene.label }}</h2>
        <p>{{ activeScene.desc }}</p>
      </div>
      <span class="grc-tag">法务与诉讼 · 租户级隔离</span>
    </div>
    <component :is="activeView" :permission-set="props.permissionSet" />
  </div>
</template>
