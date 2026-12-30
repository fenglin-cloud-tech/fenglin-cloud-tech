<script setup>
defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: '' },
  personas: { type: Array, default: () => [] },
  showPersona: { type: Boolean, default: false },
  term: { type: String, default: '' },
  campusId: { type: String, default: '' },
  terms: { type: Array, default: () => [] },
  campuses: { type: Array, default: () => [] },
  title: { type: String, default: '' },
  kicker: { type: String, default: '' },
  denied: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change', 'term-change', 'campus-change'])
</script>

<template>
  <header class="edu-topbar">
    <div class="edu-topbar-title">
      <strong>{{ title || '教育工作台' }}</strong>
      <span>{{ kicker || 'FENGLIN EDU' }}</span>
    </div>

    <div v-if="!denied" class="edu-context">
      <div v-if="showPersona" class="edu-context-field">
        <label for="edu-persona">视角</label>
        <select
          id="edu-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in personas" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </div>

      <div class="edu-context-field">
        <label for="edu-term">学期</label>
        <select
          id="edu-term"
          :value="term"
          aria-label="选择学期"
          @change="emit('term-change', $event.target.value)"
        >
          <option v-for="item in terms" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>

      <div class="edu-context-field">
        <label for="edu-campus">校区</label>
        <select
          id="edu-campus"
          :value="campusId"
          aria-label="选择校区"
          @change="emit('campus-change', $event.target.value)"
        >
          <option value="">全部校区</option>
          <option v-for="item in campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>

      <button
        class="edu-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/edu/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="edu-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>

      <div class="edu-user">
        <strong>{{ userName || '当前用户' }}</strong>
        <span>{{ tenantName || '丰麟云创示范集团' }}</span>
      </div>
    </div>
  </header>
</template>
