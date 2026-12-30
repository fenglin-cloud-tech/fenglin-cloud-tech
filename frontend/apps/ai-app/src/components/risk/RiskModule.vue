<script setup>
import { ref } from 'vue'
import ChurnView from './ChurnView.vue'
import AnomalyView from './AnomalyView.vue'
import { RISK_TABS } from '../../constants'

const props = defineProps({
  sub: { type: String, default: 'churn' },
  refreshToken: { type: Number, default: 0 }
})

const active = ref(RISK_TABS.some(item => item.key === props.sub) ? props.sub : 'churn')
</script>

<template>
  <div class="ai-module ai-risk">
    <nav class="ai-subtabs" aria-label="风险预警子页签">
      <button
        v-for="item in RISK_TABS"
        :key="item.key"
        class="ai-subtab"
        :class="{ active: active === item.key }"
        type="button"
        @click="active = item.key"
      >
        {{ item.label }}
      </button>
    </nav>

    <ChurnView v-if="active === 'churn'" :refresh-token="refreshToken" />
    <AnomalyView v-else :refresh-token="refreshToken" />
  </div>
</template>
