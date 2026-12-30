<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { budgetCheckLevelMeta, budgetVersionStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const versions = ref([])
const selectedId = ref('')
const detail = ref(null)
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const detailError = ref('')

const version = computed(() => detail.value?.version || null)
const checks = computed(() => detail.value?.checks || [])
const blocks = computed(() => checks.value.filter(item => item.level === 'BLOCK'))
const warnings = computed(() => checks.value.filter(item => item.level === 'WARN'))
const passes = computed(() => checks.value.filter(item => item.level === 'PASS'))

async function loadVersions() {
  loading.value = true
  error.value = ''
  try {
    const data = await props.client.budgetVersions()
    versions.value = data?.items || []
    const preferred = versions.value.find(item => item.isCurrent)
      || versions.value.find(item => item.status === 'SUBMITTED')
      || versions.value[0]
    selectedId.value = preferred?.id || ''
    if (selectedId.value) {
      await loadDetail(selectedId.value)
    }
  } catch (e) {
    error.value = e.message || '预算版本加载失败'
  } finally {
    loading.value = false
  }
}

async function loadDetail(id) {
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await props.client.budgetVersion(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '预算检查结果加载失败'
  } finally {
    detailLoading.value = false
  }
}

function onVersionChange(id) {
  selectedId.value = id
  loadDetail(id)
}

onMounted(loadVersions)
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>预算版本</span>
          <select :value="selectedId" aria-label="选择预算检查版本" @change="onVersionChange($event.target.value)">
            <option v-for="item in versions" :key="item.id" :value="item.id">
              {{ item.modelName }} · {{ item.no }} {{ item.name }}（{{ budgetVersionStatusMeta(item.status).label }}）
            </option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn" type="button" @click="loadDetail(selectedId)">重新检查</button>
        </div>
      </div>
    </section>

    <StatusState v-if="loading || detailLoading" state="loading" title="正在执行预算检查…" />
    <StatusState v-else-if="error || detailError" state="error" title="预算检查失败" :description="error || detailError" @retry="loadVersions" />
    <StatusState
      v-else-if="!detail"
      state="empty"
      title="暂无预算检查结果"
      description="请选择其他预算版本，或先完成预算编制。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi is-ok">
          <span>通过</span>
          <b class="fin-num">{{ passes.length }}</b>
          <em>规则校验通过</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>预警</span>
          <b class="fin-num">{{ warnings.length }}</b>
          <em>需关注的预算风险</em>
        </div>
        <div class="fin-kpi" :class="blocks.length ? 'is-danger' : 'is-ok'">
          <span>阻断</span>
          <b class="fin-num">{{ blocks.length }}</b>
          <em>{{ blocks.length ? '提交审批将被拦截' : '无阻断项' }}</em>
        </div>
        <div class="fin-kpi">
          <span>检查版本</span>
          <b class="fin-num">{{ version.no }}</b>
          <em>{{ budgetVersionStatusMeta(version.status).label }} · {{ checks.length }} 项检查</em>
        </div>
      </section>

      <section v-if="blocks.length" class="fin-card fin-blocked">
        <h3 class="fin-blocked-title">预算检查存在 {{ blocks.length }} 项阻断</h3>
        <ul>
          <li v-for="item in blocks" :key="item.id">{{ item.detail }}</li>
        </ul>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>预算检查结果</h3>
            <p class="fin-muted">提交前自动执行总额、执行率、维度完整性、零预算与编制说明检查。</p>
          </div>
          <StatusBadge
            :label="blocks.length ? '存在阻断' : (warnings.length ? '存在预警' : '全部通过')"
            :tone="blocks.length ? 'danger' : (warnings.length ? 'warn' : 'ok')"
          />
        </div>
        <StatusState v-if="!checks.length" state="empty" title="暂无检查项" description="该版本尚未生成预算检查结果。" />
        <ul v-else class="fin-check-list">
          <li v-for="check in checks" :key="check.id">
            <span class="fin-check-icon" :class="check.level === 'PASS' ? 'ok' : 'warn'">
              {{ check.level === 'PASS' ? '✓' : (check.level === 'BLOCK' ? '!' : '—') }}
            </span>
            <div class="fin-check-label">
              <b>{{ check.title }}</b>
              <span class="fin-check-detail">{{ check.detail }}</span>
              <span class="fin-cell-sub fin-muted">{{ check.source }} · 目标 {{ check.target }} · 实际 {{ check.value }}</span>
            </div>
            <StatusBadge :label="budgetCheckLevelMeta(check.level).label" :tone="budgetCheckLevelMeta(check.level).tone" />
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>
