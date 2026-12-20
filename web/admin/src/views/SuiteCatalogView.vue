<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import { SUITE_BY_CODE, PLATFORM_UNIT_TOTAL } from '../../../shared/suite-catalog'
import { coverageOfSuite, resourceSummaryOfSuite, unitRowsWithConfig } from '../suite/coverage'
import AdminShell from '../components/AdminShell.vue'

const router = useRouter()

const filters = reactive({ keyword: '', industryCode: '', status: '' })
const suites = ref([])
const total = ref(0)
const loading = ref(true)
const error = ref('')
const selectedCode = ref('')
const detail = ref(null)
const detailLoading = ref(false)

const coverage = computed(() => coverageOfSuite(detail.value))
const resources = computed(() => resourceSummaryOfSuite(detail.value))
const unitRows = computed(() => unitRowsWithConfig(detail.value))
const catalogSuite = computed(() => SUITE_BY_CODE[selectedCode.value] || null)
const publishedCount = computed(() => suites.value.filter(item => item.status === 'PUBLISHED').length)

async function loadList() {
  loading.value = true
  error.value = ''
  try {
    const page = await api.suites(session.token, { ...filters, size: 100 })
    suites.value = page.items || []
    total.value = page.total ?? suites.value.length
    if (!suites.value.some(item => item.suiteCode === selectedCode.value)) {
      selectedCode.value = suites.value[0]?.suiteCode || ''
    }
    if (selectedCode.value) {
      await loadDetail(selectedCode.value)
    } else {
      detail.value = null
    }
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function loadDetail(suiteCode) {
  detailLoading.value = true
  try {
    detail.value = await api.suiteDetail(session.token, suiteCode)
  } catch (e) {
    detail.value = null
    error.value = e.message
  } finally {
    detailLoading.value = false
  }
}

function selectSuite(suiteCode) {
  if (suiteCode === selectedCode.value) {
    return
  }
  selectedCode.value = suiteCode
  loadDetail(suiteCode)
}

function provision() {
  router.push({ name: 'suite-provisioning', query: { suite: selectedCode.value } })
}

function manageTenant() {
  router.push({ name: 'tenant-suites' })
}

onMounted(loadList)
</script>

<template>
  <AdminShell
    title="行业套件目录"
    :subtitle="`平台级套件定义（只读）：首发 ${total || 7} 个套件、${PLATFORM_UNIT_TOTAL} 个业务单元，版本发布后不可变；差异只落在配置与开关`"
  >
    <template #actions>
      <button class="btn" type="button" @click="loadList">刷新</button>
    </template>

    <div class="stats">
      <div class="stat">
        <span class="muted" style="font-size: 12px;">套件总数</span>
        <div class="num">{{ total || suites.length }}</div>
      </div>
      <div class="stat">
        <span class="muted" style="font-size: 12px;">已发布</span>
        <div class="num">{{ publishedCount }}</div>
      </div>
      <div class="stat">
        <span class="muted" style="font-size: 12px;">平台单元目录</span>
        <div class="num">{{ PLATFORM_UNIT_TOTAL }}</div>
      </div>
    </div>

    <div class="error" style="margin-bottom: 10px;">{{ error }}</div>

    <section class="card suite-filters">
      <input v-model="filters.keyword" placeholder="搜索套件编码或名称" aria-label="搜索套件" />
      <input v-model="filters.industryCode" placeholder="行业编码，如 MANUFACTURING_DISCRETE" aria-label="行业编码" />
      <select v-model="filters.status" aria-label="套件状态">
        <option value="">全部状态</option>
        <option value="PUBLISHED">PUBLISHED</option>
        <option value="DRAFT">DRAFT</option>
        <option value="DEPRECATED">DEPRECATED</option>
      </select>
      <button class="btn primary" type="button" @click="loadList">筛选</button>
    </section>

    <div v-if="loading" class="card muted">正在加载套件目录…</div>
    <div v-else-if="!suites.length" class="card muted">没有匹配的套件。</div>

    <div v-else class="suite-layout">
      <aside class="card suite-list">
        <button
          v-for="item in suites"
          :key="item.suiteCode"
          type="button"
          class="suite-item"
          :class="{ active: item.suiteCode === selectedCode }"
          @click="selectSuite(item.suiteCode)"
        >
          <div class="suite-item-head">
            <strong>{{ item.suiteName }}</strong>
            <span class="pill" :class="{ gray: item.status !== 'PUBLISHED' }">{{ item.status }}</span>
          </div>
          <div class="muted suite-item-meta">{{ item.suiteCode }} · v{{ item.latestVersion }}</div>
          <div class="muted suite-item-desc">{{ item.description }}</div>
        </button>
      </aside>

      <section class="card suite-detail">
        <div v-if="detailLoading" class="muted">正在加载套件清单…</div>
        <template v-else-if="detail">
          <div class="suite-detail-head">
            <div>
              <h2 style="font-size: 18px;">{{ detail.suiteName }}</h2>
              <p class="muted" style="font-size: 12px; margin-top: 6px;">
                {{ detail.suiteCode }} · {{ detail.industryCode }} · v{{ detail.latestVersion }} ·
                最低平台版本 {{ detail.minPlatformVersion }}
              </p>
              <p class="muted" style="font-size: 12px; margin-top: 4px;">
                checksum {{ detail.version?.checksum }} · 发布于 {{ detail.version?.publishedAt }}
              </p>
            </div>
            <div style="display: flex; gap: 8px;">
              <button class="btn primary" type="button" @click="provision">开通到租户</button>
              <button class="btn" type="button" @click="manageTenant">已安装实例</button>
            </div>
          </div>

          <div class="coverage-grid">
            <div class="coverage-cell">
              <span class="muted">单元覆盖度</span>
              <strong>{{ coverage.coveragePercent }}%</strong>
              <span class="muted">{{ coverage.unitCount }} / {{ PLATFORM_UNIT_TOTAL }} 个单元</span>
            </div>
            <div class="coverage-cell">
              <span class="muted">必选 / 可选</span>
              <strong>{{ coverage.requiredCount }} / {{ coverage.optionalCount }}</strong>
              <span class="muted">必选单元不可被套餐排除</span>
            </div>
            <div class="coverage-cell">
              <span class="muted">应用入口</span>
              <strong>{{ coverage.appCount }}</strong>
              <span class="muted">{{ coverage.domainCount }} 个业务域</span>
            </div>
            <div class="coverage-cell">
              <span class="muted">未覆盖单元</span>
              <strong>{{ coverage.missingUnitCount }}</strong>
              <span class="muted">按需单独开通或后续版本补齐</span>
            </div>
          </div>

          <div class="coverage-bar" role="img" :aria-label="`单元覆盖度 ${coverage.coveragePercent}%`">
            <span :style="{ width: `${coverage.coveragePercent}%` }"></span>
          </div>

          <div class="domain-chips">
            <span class="muted" style="font-size: 12px;">业务域</span>
            <span v-for="domain in coverage.domains" :key="domain.code" class="chip">
              {{ domain.label }} · {{ domain.code }}
            </span>
          </div>

          <div class="resource-grid">
            <div v-for="item in resources" :key="item.key" class="resource-cell">
              <strong>{{ item.count }}</strong>
              <span class="muted">{{ item.label }}</span>
            </div>
          </div>

          <h3 class="section-title">包含单元（{{ coverage.unitCount }}）</h3>
          <table>
            <thead>
              <tr><th>单元</th><th>业务域</th><th>应用 ID / 入口</th><th>类型</th><th>差异配置</th></tr>
            </thead>
            <tbody>
              <tr v-for="unit in unitRows" :key="unit.unitCode">
                <td>
                  <strong>{{ unit.unitCode }}</strong>
                  <span class="muted"> {{ unit.name }}</span>
                </td>
                <td>{{ unit.domainLabel }}</td>
                <td>
                  <div v-for="appId in unit.appIds" :key="appId" class="mono">{{ appId }}</div>
                  <div class="muted mono">{{ unit.entryPath }}</div>
                </td>
                <td>
                  <span class="pill" :class="{ gray: !unit.required }">{{ unit.required ? '必选' : '可选' }}</span>
                </td>
                <td class="mono muted">
                  <span v-if="!unit.configEntries.length">—</span>
                  <div v-for="[key, value] in unit.configEntries" :key="key">{{ key }} = {{ value }}</div>
                </td>
              </tr>
            </tbody>
          </table>

          <h3 class="section-title">套件差异配置</h3>
          <div v-if="catalogSuite" class="config-list">
            <span v-for="(value, key) in catalogSuite.config" :key="key" class="chip mono">
              {{ key }} = {{ value }}
            </span>
          </div>
          <p v-else class="muted" style="font-size: 12px;">后端未提供差异配置快照，待 suite_unit.config_json 补齐。</p>

          <h3 class="section-title">KPI 模板（{{ (detail.kpis || []).length }}）</h3>
          <table>
            <thead>
              <tr><th>kpiCode</th><th>名称</th><th>口径</th><th>数据集</th><th>维度</th><th>目标</th></tr>
            </thead>
            <tbody>
              <tr v-for="kpi in detail.kpis" :key="kpi.kpiCode">
                <td class="mono">{{ kpi.kpiCode }}</td>
                <td>{{ kpi.name }}</td>
                <td class="muted">{{ kpi.formula }}</td>
                <td class="mono muted">{{ kpi.datasetCode }}</td>
                <td class="muted">{{ (kpi.dimensions || []).join('、') }}</td>
                <td>{{ kpi.target }}</td>
              </tr>
            </tbody>
          </table>

          <h3 class="section-title">能力缺口提示</h3>
          <div class="gap-box">
            <span v-if="catalogSuite?.capabilityNote" class="pill red">{{ catalogSuite.capabilityNote }}</span>
            <ul>
              <li v-for="gap in catalogSuite?.gaps || ['暂无缺口记录。']" :key="gap">{{ gap }}</li>
            </ul>
            <p class="muted" style="font-size: 12px; margin-top: 8px;">
              缺口口径来自设计文档 01 §3.3（套件 v1.0.0）；不属于 04 接口字段，由前端随目录展示，供销售与交付评估时参考。
            </p>
          </div>

          <h3 class="section-title">角色模板（{{ (detail.roles || []).length }}）</h3>
          <div class="config-list">
            <span v-for="role in detail.roles" :key="role.roleCode" class="chip">
              {{ role.roleCode }}
              <span class="muted">{{ role.roleType }}</span>
            </span>
          </div>

          <h3 class="section-title">预置主数据与示例单据</h3>
          <div class="two-col">
            <div>
              <p class="muted" style="font-size: 12px;">主数据 {{ (detail.masterData || []).length }} 条</p>
              <table>
                <thead><tr><th>dataSet</th><th>naturalKey</th><th>所属域</th></tr></thead>
                <tbody>
                  <tr v-for="row in detail.masterData" :key="`${row.dataSet}:${row.naturalKey}`">
                    <td>{{ row.dataSet }}</td>
                    <td class="mono">{{ row.naturalKey }}</td>
                    <td>{{ row.ownerDomain }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div>
              <p class="muted" style="font-size: 12px;">示例单据 {{ (detail.sampleDocuments || []).length }} 条</p>
              <table>
                <thead><tr><th>docType</th><th>单元</th><th>场景</th></tr></thead>
                <tbody>
                  <tr v-for="doc in detail.sampleDocuments" :key="doc.sampleCode">
                    <td>{{ doc.docType }}</td>
                    <td class="mono">{{ doc.unitCode }}</td>
                    <td class="muted">{{ doc.scenario }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </template>
        <p v-else class="muted">请选择左侧套件查看详情。</p>
      </section>
    </div>
  </AdminShell>
</template>
