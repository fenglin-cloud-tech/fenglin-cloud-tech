<script setup>
import { inject, onMounted, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { formatDateTime } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 }
})

const { client } = inject('bi')

const items = ref([])
const loading = ref(false)
const error = ref('')
const keyword = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.glossary({ keyword: keyword.value.trim() })
    items.value = data.items || []
  } catch (e) {
    error.value = e.message || '业务术语加载失败'
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  load()
}

watch(() => props.refreshToken, load)
onMounted(load)
</script>

<template>
  <section class="bi-glossary">
    <div class="bi-toolbar bi-panel">
      <div class="bi-search">
        <input
          v-model="keyword"
          type="search"
          placeholder="搜索术语、英文名或定义"
          aria-label="搜索业务术语"
          @keyup.enter="load"
        />
        <button class="bi-btn primary" type="button" @click="load">搜索</button>
      </div>
      <div class="bi-toolbar-filters">
        <span class="bi-muted">业务术语表由数据治理委员会维护，指标口径引用术语定义</span>
        <button class="bi-btn ghost" type="button" @click="reset">重置</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载业务术语…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="业务术语加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的业务术语"
      description="尝试更换关键词，或联系数据治理专员补充术语。"
    />

    <div v-else class="bi-glossary-grid">
      <article v-for="(item, index) in items" :key="item.id" class="bi-panel bi-glossary-card" :style="{ animationDelay: `${index * 40}ms` }">
        <header>
          <div>
            <h3>{{ item.term }}</h3>
            <span>{{ item.english }}</span>
          </div>
          <span class="bi-badge" :class="item.status === 'PUBLISHED' ? 'is-ok' : 'is-warn'">
            {{ item.status === 'PUBLISHED' ? '已发布' : '草稿' }}
          </span>
        </header>
        <p>{{ item.definition }}</p>
        <div class="bi-tag-row">
          <span class="bi-badge is-quiet">{{ item.domain }}</span>
          <span v-for="synonym in item.synonyms" :key="synonym" class="bi-tag">{{ synonym }}</span>
        </div>
        <div class="bi-glossary-metrics">
          <span>关联指标</span>
          <code v-for="metric in item.relatedMetrics" :key="metric">{{ metric }}</code>
          <span v-if="!item.relatedMetrics?.length" class="bi-muted">暂无</span>
        </div>
        <footer>
          <span>负责人 {{ item.owner }}</span>
          <span class="bi-muted">更新 {{ formatDateTime(item.updatedAt) }}</span>
        </footer>
      </article>
    </div>
  </section>
</template>
