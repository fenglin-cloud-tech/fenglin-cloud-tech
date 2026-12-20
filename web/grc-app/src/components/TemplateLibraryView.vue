<script setup>
import { computed, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { CLAUSE_RISKS } from '../constants'
import { dateText } from '../format'

const props = defineProps({
  templates: { type: Array, default: () => [] },
  clauses: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['retry', 'apply-template', 'create'])

const selectedTemplateId = ref(props.templates[0]?.id || '')
const selectedClauseId = ref('')
const keyword = ref('')
const risk = ref('ALL')

watch(
  () => props.templates,
  list => {
    if (!selectedTemplateId.value && list.length) {
      selectedTemplateId.value = list[0].id
    }
  }
)

const selectedTemplate = computed(
  () => props.templates.find(item => item.id === selectedTemplateId.value) || null
)

const filteredClauses = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.clauses.filter(item => {
    if (risk.value !== 'ALL' && item.risk !== risk.value) {
      return false
    }
    if (!text) {
      return true
    }
    return `${item.title} ${item.category} ${item.content}`.toLowerCase().includes(text)
  })
})

const selectedClause = computed(
  () => props.clauses.find(item => item.id === selectedClauseId.value) || null
)

const riskCategories = computed(() => {
  const set = new Set(props.clauses.map(item => item.category).filter(Boolean))
  return [...set]
})

function selectClause(item) {
  selectedClauseId.value = selectedClauseId.value === item.id ? '' : item.id
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载模板与条款库…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="模板与条款库加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <div v-else class="grc-library-layout">
    <section class="grc-card">
      <header class="grc-card-head">
        <h2>合同模板</h2>
        <span class="grc-head-note">{{ templates.length }} 套 · 法务维护</span>
      </header>
      <div class="grc-card-body">
        <div v-if="!templates.length" class="grc-muted">暂无合同模板</div>
        <div v-else class="grc-template-list">
          <article
            v-for="item in templates"
            :key="item.id"
            class="grc-template-card"
            :class="{ 'is-active': item.id === selectedTemplateId }"
            @click="selectedTemplateId = item.id"
          >
            <div class="grc-template-head">
              <div style="min-width: 0;">
                <h3>{{ item.name }}</h3>
                <div class="grc-template-meta" style="margin-top: 4px; padding-top: 0; border-top: 0;">
                  <span>{{ item.code }}</span>
                  <span>{{ item.version }}</span>
                  <StatusBadge :value="item.type" kind="type" />
                </div>
              </div>
              <span class="grc-badge ok">{{ item.status === 'PUBLISHED' ? '已发布' : item.status }}</span>
            </div>
            <p class="grc-template-desc">{{ item.description }}</p>
            <div class="grc-template-meta">
              <span>条款 {{ item.clauseCount || item.clauses?.length || 0 }} 条</span>
              <span>累计使用 {{ item.usageCount || 0 }} 次</span>
              <span>维护人 {{ item.owner }}</span>
              <span>更新 {{ dateText(item.updatedAt) }}</span>
            </div>
            <div v-if="item.id === selectedTemplateId && item.clauses?.length" style="margin-top: 10px;">
              <div class="grc-summary-line" style="padding: 0 0 6px;">
                <span>模板条款</span>
                <span class="grc-muted">{{ item.clauses.length }} 条</span>
              </div>
              <div style="display: flex; flex-wrap: wrap; gap: 6px;">
                <span v-for="clause in item.clauses" :key="clause.id" class="grc-tag">
                  {{ clause.title }}
                </span>
              </div>
              <button
                v-if="canWrite"
                class="grc-btn small primary"
                type="button"
                style="margin-top: 10px;"
                @click.stop="emit('apply-template', item)"
              >
                套用模板起草
              </button>
            </div>
          </article>
        </div>
      </div>
    </section>

    <section class="grc-card">
      <header class="grc-card-head">
        <h2>条款库</h2>
        <span class="grc-head-note">{{ filteredClauses.length }} / {{ clauses.length }} 条</span>
      </header>
      <div class="grc-card-body">
        <div class="grc-filter-row" style="margin-bottom: 10px;">
          <label class="grc-field grc-search" style="flex: 1 1 200px;">
            <span class="grc-field-label">条款检索</span>
            <input
              v-model="keyword"
              class="grc-input"
              type="search"
              placeholder="条款标题、分类或正文关键词"
              aria-label="条款检索"
            />
          </label>
          <label class="grc-field">
            <span class="grc-field-label">风险等级</span>
            <select v-model="risk" class="grc-select" aria-label="条款风险等级">
              <option value="ALL">全部风险</option>
              <option v-for="item in CLAUSE_RISKS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
        </div>
        <div v-if="selectedClause" class="grc-confirm-box" style="margin-bottom: 10px;">
          <strong>{{ selectedClause.title }}</strong>
          <span class="grc-risk" :class="String(selectedClause.risk).toLowerCase()" style="margin-left: 6px;">
            {{ selectedClause.riskLabel }}
          </span>
          <p style="margin-top: 6px;">{{ selectedClause.content }}</p>
          <p class="grc-form-hint" style="margin-top: 6px;">
            {{ selectedClause.code }} · {{ selectedClause.category }} · 累计引用 {{ selectedClause.usageCount }} 次
          </p>
        </div>
        <div v-if="!filteredClauses.length" class="grc-muted">没有匹配的条款</div>
        <div v-else class="grc-clause-library">
          <button
            v-for="item in filteredClauses"
            :key="item.id"
            type="button"
            class="grc-clause-row"
            :class="{ 'is-active': item.id === selectedClauseId }"
            @click="selectClause(item)"
          >
            <span class="grc-clause-row-title">
              <span class="grc-clause-code">{{ item.code }}</span>
              {{ item.title }}
              <span class="grc-risk" :class="String(item.risk).toLowerCase()">{{ item.riskLabel }}</span>
            </span>
            <span class="grc-clause-row-preview">{{ item.content }}</span>
          </button>
        </div>
        <div class="grc-summary-line" style="padding: 10px 0 0; border-top: 1px dashed #e8eef0; margin-top: 10px;">
          <span>条款分类 {{ riskCategories.length }} 类</span>
          <button v-if="canWrite" class="grc-link" type="button" @click="emit('create')">起草新合同</button>
        </div>
      </div>
    </section>
  </div>
</template>
