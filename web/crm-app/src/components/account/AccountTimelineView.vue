<script setup>
import { computed, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { ACTIVITY_TYPES, TIMELINE_TYPES } from '../../constants'
import { timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'open-account'])

const keyword = ref('')
const type = ref('ALL')

const filtered = computed(() => props.items.filter(item => {
  const matchType = type.value === 'ALL' || item.type === type.value
  const text = keyword.value.trim().toLowerCase()
  const matchText = !text || [item.title, item.content, item.accountName, item.actor]
    .some(value => String(value || '').toLowerCase().includes(text))
  return matchType && matchText
}))

const groups = computed(() => {
  const map = new Map()
  filtered.value.forEach(item => {
    const day = String(item.at || '').slice(0, 10)
    if (!map.has(day)) {
      map.set(day, [])
    }
    map.get(day).push(item)
  })
  return [...map.entries()].map(([day, rows]) => ({ day, rows }))
})

function toneOf(item) {
  const tone = TIMELINE_TYPES.find(entry => entry.value === item.type)?.tone
  return tone && tone !== 'gray' ? `is-${tone}` : ''
}
</script>

<template>
  <section>
    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="keyword"
            class="crm-input"
            type="search"
            placeholder="活动主题 / 内容 / 客户"
            aria-label="搜索活动"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">活动类型</span>
          <select v-model="type" class="crm-select" aria-label="活动类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in ACTIVITY_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <span class="crm-muted" style="font-size: 11.5px;">共 {{ filtered.length }} 条活动 · 按时间倒序</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载活动时间线…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!filtered.length"
      state="empty"
      title="暂无活动记录"
      description="在客户 360 详情中记录电话、拜访与备注后，这里会汇总全部客户的活动。"
    />
    <div v-else class="crm-card">
      <div class="crm-card-body">
        <div v-for="group in groups" :key="group.day" style="margin-bottom: 18px;">
          <div class="crm-cell-no" style="margin-bottom: 10px;">{{ group.day }}</div>
          <div class="crm-timeline">
            <div v-for="item in group.rows" :key="item.id" class="crm-timeline-item" :class="toneOf(item)">
              <span class="crm-timeline-dot" aria-hidden="true"></span>
              <div class="crm-timeline-body">
                <div class="crm-timeline-title">
                  {{ item.title }}
                  <StatusBadge kind="timeline" :value="item.type" />
                </div>
                <div class="crm-timeline-meta">
                  <button
                    class="crm-link-btn"
                    type="button"
                    style="font-size: 10.5px;"
                    @click="emit('open-account', item.accountId)"
                  >
                    {{ item.accountName || '未关联客户' }}
                  </button>
                  <span>{{ item.actor || '—' }}</span>
                  <span>{{ timeText(item.at) }}</span>
                </div>
                <p v-if="item.content" class="crm-timeline-content">{{ item.content }}</p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
