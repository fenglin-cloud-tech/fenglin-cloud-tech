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
const gaps = computed(() => catalogSuite.value?.gaps || [])
const p0GapCount = computed(() => gaps.value
  .filter(gap => gap.priority === 'P0' && !gap.status)
  .length)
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
    :subtitle="`平台级套件定义（只读）：首发 ${total || 7} 个套件、${PLATFORM_UNIT_TOTAL} 个业务单元；套件编码、名称与单元清单以行业内容包 suite.yaml 为准，版本发布后不可变`"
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
                <span v-if="catalogSuite?.releaseStatus"> · 内容评审：{{ catalogSuite.releaseStatus }}</span>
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
              <tr><th>单元</th><th>业务域</th><th>应用 ID / 入口</th><th>类型</th></tr>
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
              </tr>
            </tbody>
          </table>

          <h3 class="section-title">最低开通组合</h3>
          <table v-if="catalogSuite?.minimumCombos?.length">
            <thead><tr><th>组合</th><th>单元数</th><th>演示/交付场景</th><th>说明</th></tr></thead>
            <tbody>
              <tr v-for="combo in catalogSuite.minimumCombos" :key="combo.code">
                <td><strong>{{ combo.name }}</strong><div class="muted mono" style="font-size: 11px;">{{ combo.code }}</div></td>
                <td>{{ combo.unitCount }}</td>
                <td class="muted">{{ combo.scenario }}</td>
                <td class="muted">{{ combo.note }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="muted" style="font-size: 12px;">内容包未提供最低开通组合。</p>

          <h3 class="section-title">可选加购建议（{{ catalogSuite?.addOns?.length || 0 }}）</h3>
          <div v-if="catalogSuite?.addOns?.length" class="gap-box" style="background: #f7fbfc; border-color: var(--line);">
            <ul style="margin: 0; padding-left: 18px;">
              <li v-for="addOn in catalogSuite.addOns" :key="addOn.appId">
                <span class="mono">{{ addOn.appId }}</span>：{{ addOn.reason }}
              </li>
            </ul>
            <p class="muted" style="font-size: 12px; margin-top: 8px;">
              这些单元不在套件包含清单内，需在开通后按加购流程启用（04 §2.1.1 未定义开通期单元选择字段）。
            </p>
          </div>
          <p v-else class="muted" style="font-size: 12px;">内容包未提供加购建议。</p>

          <h3 class="section-title">依赖与集成</h3>
          <div class="domain-chips">
            <span class="chip">平台服务 {{ catalogSuite?.dependencySummary?.platformServices || 0 }} 个</span>
            <span class="chip">中间件依赖 {{ catalogSuite?.dependencySummary?.middleware || 0 }} 项</span>
            <span class="chip">单元事件/接口边 {{ catalogSuite?.dependencySummary?.unitEdges || 0 }} 条</span>
          </div>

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

          <h3 class="section-title">能力缺口提示（{{ gaps.length }}）</h3>
          <div class="gap-box">
            <span v-if="p0GapCount" class="pill red">P0 {{ p0GapCount }} 项，影响行业可售</span>
            <ul>
              <li v-for="gap in gaps" :key="gap.id">
                <span class="mono">{{ gap.id }}</span>
                <span class="pill" :class="gap.priority === 'P0' ? 'red' : 'gray'">{{ gap.priority }}</span>
                {{ gap.title }}
                <span v-if="gap.status" class="pill gray">{{ gap.status }}</span>
              </li>
              <li v-if="!gaps.length">暂无缺口记录。</li>
            </ul>
            <p class="muted" style="font-size: 12px; margin-top: 8px;">
              缺口口径来自行业内容包 v2 的 gaps.md；不属于 04 接口字段，由前端随目录展示，供销售与交付评估时参考。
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
