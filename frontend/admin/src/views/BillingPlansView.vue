<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import StatusPill from '../components/StatusPill.vue'
import { EDITION_LABELS, METER_META, meterLabel } from '../billing/labels'
import { formatDate, formatMoney } from '../billing/format'

const plans = ref([])
const selectedCode = ref('')
const detail = ref(null)
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const notice = ref('')
const saving = ref(false)

const planForm = ref({
  planCode: '',
  productCode: 'FL-HUB',
  planName: '',
  edition: 'PRO',
  description: ''
})

function emptyMeter(meterCode, includedQty, overagePrice, enforcement) {
  return { meterCode, includedQty, overagePrice, enforcement }
}

const versionForm = ref({
  billingCycle: 'MONTH',
  currency: 'CNY',
  basePrice: '12800.0000',
  minSeats: 50,
  maxSeats: 500,
  quotaSeat: 500,
  quotaApiQps: 120,
  quotaStorageGb: 500,
  effectiveFrom: new Date().toISOString().slice(0, 10),
  meters: [
    emptyMeter('seat_active', '500', '38.0000', 'HARD'),
    emptyMeter('unit_subscribed', '38', '0.0000', 'HARD'),
    emptyMeter('api_calls', '5000000', '0.0000', 'SOFT')
  ],
  units: ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8'].map(unitCode => ({
    unitCode,
    included: true,
    addonPrice: '0.0000',
    defaultSeats: null
  }))
})

const sortedVersions = computed(() => {
  // 后端详情契约（04 §2.2.1）：单个 version + 平级 meters/units；
  // 兼容历史上的 versions 数组（数组元素自带 meters/units）。
  const raw = detail.value?.versions
    || (detail.value?.version ? [detail.value.version] : [])
  return raw.map(version => ({
    ...version,
    meters: version.meters || detail.value?.meters || [],
    units: version.units || detail.value?.units || []
  })).sort((a, b) => b.version - a.version)
})

function normalizeError(e) {
  const details = e.details ? `（${JSON.stringify(e.details)}）` : ''
  return `${e.code ? `[${e.code}] ` : ''}${e.message}${details}`
}

async function loadPlans() {
  loading.value = true
  error.value = ''
  try {
    const data = await api.billingPlans(session.token, { size: 100 })
    plans.value = data?.items || data || []
    if (!selectedCode.value && plans.value.length) {
      selectedCode.value = plans.value[0].planCode
    }
    if (selectedCode.value) {
      await loadDetail()
    }
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    loading.value = false
  }
}

async function loadDetail() {
  if (!selectedCode.value) {
    return
  }
  detailLoading.value = true
  try {
    detail.value = await api.billingPlan(session.token, selectedCode.value)
  } catch (e) {
    error.value = normalizeError(e)
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

async function selectPlan(planCode) {
  selectedCode.value = planCode
  notice.value = ''
  await loadDetail()
}

async function createPlan() {
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const created = await api.createBillingPlan(session.token, { ...planForm.value })
    notice.value = `套餐 ${created.planCode} 已创建为草稿，请继续创建并发布版本`
    planForm.value = { planCode: '', productCode: 'FL-HUB', planName: '', edition: 'PRO', description: '' }
    selectedCode.value = created.planCode
    await loadPlans()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function createVersion() {
  if (!detail.value) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const body = {
      billingCycle: versionForm.value.billingCycle,
      currency: versionForm.value.currency,
      basePrice: versionForm.value.basePrice,
      minSeats: Number(versionForm.value.minSeats),
      maxSeats: Number(versionForm.value.maxSeats),
      quota: {
        seat: Number(versionForm.value.quotaSeat),
        apiQps: Number(versionForm.value.quotaApiQps),
        storageGb: Number(versionForm.value.quotaStorageGb)
      },
      meters: versionForm.value.meters.map(meter => ({
        meterCode: meter.meterCode,
        includedQty: String(meter.includedQty),
        overagePrice: String(meter.overagePrice),
        aggregation: METER_META[meter.meterCode]?.aggregation || 'SUM',
        resetPeriod: METER_META[meter.meterCode]?.resetPeriod || 'MONTH',
        enforcement: meter.enforcement
      })),
      units: versionForm.value.units
        .filter(unit => unit.unitCode)
        .map(unit => ({
          unitCode: unit.unitCode,
          included: Boolean(unit.included),
          addonPrice: String(unit.addonPrice),
          defaultSeats: unit.defaultSeats ?? null
        }))
    }
    const created = await api.createBillingPlanVersion(session.token, detail.value.planCode, body)
    notice.value = `版本 v${created.version} 已创建为草稿；版本发布后不可修改，改价请继续发新版本`
    await loadPlans()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function publish(version) {
  if (!detail.value || !window.confirm(`确认发布 ${detail.value.planCode} v${version.version}？发布后价格与权益不可变。`)) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.publishBillingPlanVersion(session.token, detail.value.planCode, version.version)
    notice.value = `${detail.value.planCode} v${version.version} 已发布，后续订阅按新版本固化`
    await loadPlans()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

function addMeterRow() {
  versionForm.value.meters.push(emptyMeter('storage_gb', '500', '0.0000', 'SOFT'))
}

function removeMeterRow(index) {
  versionForm.value.meters.splice(index, 1)
}

function addUnitRow() {
  versionForm.value.units.push({
    unitCode: '',
    included: false,
    addonPrice: '480.0000',
    defaultSeats: null
  })
}

function removeUnitRow(index) {
  versionForm.value.units.splice(index, 1)
}

function quotaText(quota, key) {
  const value = quota?.[key]
  return value === null || value === undefined ? '不限' : value
}

onMounted(loadPlans)
</script>

<template>
  <AdminShell
    active="plans"
    title="套餐与版本目录"
    subtitle="价格、权益、配额与单元清单以版本快照固化；发布后只读，改价必须发新版本。数据来自 /api/admin/billing/plans。"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="loadPlans">
        {{ loading ? '加载中…' : '刷新目录' }}
      </button>
    </template>

    <div v-if="error" class="alert danger">
      <span>{{ error }}</span>
      <button class="btn small" type="button" @click="error = ''">关闭</button>
    </div>
    <div v-if="notice" class="alert ok">{{ notice }}</div>

    <section class="card">
      <div class="section-head-row">
        <div>
          <h2>套餐目录</h2>
          <p class="muted">FL-HUB 平台套餐；TRIAL 是订阅状态而非套餐，试用期继承所选套餐权益。</p>
        </div>
        <span class="pill">{{ plans.length }} 个套餐</span>
      </div>
      <table>
        <thead>
          <tr>
            <th>套餐</th>
            <th>版本类型</th>
            <th>最新版本</th>
            <th>状态</th>
            <th>说明</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="plan in plans"
            :key="plan.planCode"
            :class="{ 'row-active': plan.planCode === selectedCode }"
          >
            <td>
              <strong>{{ plan.planName }}</strong>
              <div class="muted mono">{{ plan.planCode }} · {{ plan.productCode }}</div>
            </td>
            <td>{{ EDITION_LABELS[plan.edition] || plan.edition }}</td>
            <td>{{ plan.latestVersion ? `v${plan.latestVersion}` : '—' }}</td>
            <td><StatusPill :status="plan.status" /></td>
            <td class="muted cell-desc">{{ plan.description }}</td>
            <td>
              <button class="btn small" type="button" @click="selectPlan(plan.planCode)">
                查看版本
              </button>
            </td>
          </tr>
          <tr v-if="!plans.length && !loading">
            <td colspan="6" class="muted empty-cell">暂无套餐</td>
          </tr>
        </tbody>
      </table>
    </section>

    <section v-if="detail" class="card">
      <div class="section-head-row">
        <div>
          <h2>{{ detail.planName }} · {{ detail.planCode }}</h2>
          <p class="muted">
            {{ EDITION_LABELS[detail.edition] || detail.edition }} · 产品 {{ detail.productCode }} ·
            最新发布 v{{ detail.latestVersion || '—' }}
          </p>
        </div>
        <StatusPill :status="detail.status" />
      </div>

      <div v-if="detailLoading" class="muted">正在加载版本快照…</div>
      <div v-else class="version-list">
        <article v-for="version in sortedVersions" :key="version.version" class="version-card">
          <header class="version-head">
            <div>
              <h3>版本 v{{ version.version }}</h3>
              <p class="muted">
                {{ version.billingCycle === 'YEAR' ? '按年' : '按月' }} ·
                {{ formatMoney(version.basePrice, version.currency) }} ·
                席位 {{ version.minSeats }}–{{ version.maxSeats ?? '不限' }} ·
                生效 {{ formatDate(version.effectiveFrom) }}
                <span v-if="version.effectiveTo"> 至 {{ formatDate(version.effectiveTo) }}</span>
              </p>
            </div>
            <div class="version-actions">
              <StatusPill :status="version.status" />
              <button
                v-if="version.status === 'DRAFT'"
                class="btn primary small"
                type="button"
                :disabled="saving"
                @click="publish(version)"
              >
                发布版本
              </button>
            </div>
          </header>

          <div class="quota-strip">
            <span>席位配额 <b>{{ quotaText(version.quota, 'seat') }}</b></span>
            <span>API QPS <b>{{ quotaText(version.quota, 'apiQps') }}</b></span>
            <span>存储 GB <b>{{ quotaText(version.quota, 'storageGb') }}</b></span>
            <span>校验和 <b class="mono">{{ version.checksum }}</b></span>
          </div>

          <div class="version-grid">
            <div>
              <h4>计量项</h4>
              <table class="compact">
                <thead>
                  <tr><th>计量项</th><th>包含量</th><th>超额单价</th><th>执行</th><th>本期</th></tr>
                </thead>
                <tbody>
                  <tr v-for="meter in version.meters" :key="meter.meterCode">
                    <td>{{ meterLabel(meter.meterCode) }}<div class="muted mono">{{ meter.meterCode }}</div></td>
                    <td>{{ meter.includedQty }}</td>
                    <td>{{ formatMoney(meter.overagePrice) }}</td>
                    <td>{{ meter.enforcement }}</td>
                    <td>
                      <span class="pill" :class="METER_META[meter.meterCode]?.live ? 'tone-ok' : 'tone-gray'">
                        {{ METER_META[meter.meterCode]?.live ? '做实' : '留桩' }}
                      </span>
                    </td>
                  </tr>
                  <tr v-if="!version.meters.length">
                    <td colspan="5" class="muted empty-cell">内部版不计量</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div>
              <h4>单元清单（{{ version.units.length }}）</h4>
              <div class="unit-chips">
                <span
                  v-for="unit in version.units"
                  :key="unit.unitCode"
                  class="unit-chip"
                  :class="{ addon: !unit.included }"
                >
                  {{ unit.unitCode }}
                  <em v-if="!unit.included">{{ formatMoney(unit.addonPrice) }}</em>
                </span>
              </div>
              <p class="muted unit-hint">
                实心为套餐包含单元；虚线为可加购单元（含加购单价）。
              </p>
            </div>
          </div>
        </article>
        <p v-if="!sortedVersions.length" class="muted empty-cell">该套餐尚未创建版本</p>
      </div>
    </section>

    <section class="card">
      <details>
        <summary><h2 style="display: inline; font-size: 16px;">新建套餐头</h2></summary>
        <form class="form-grid" style="margin-top: 16px;" @submit.prevent="createPlan">
          <label class="field">
            <span>套餐编码</span>
            <input v-model="planForm.planCode" placeholder="ENTERPRISE" required />
          </label>
          <label class="field">
            <span>产品编码</span>
            <input v-model="planForm.productCode" placeholder="FL-HUB" required />
          </label>
          <label class="field">
            <span>套餐名称</span>
            <input v-model="planForm.planName" placeholder="企业版" required />
          </label>
          <label class="field">
            <span>版本类型</span>
            <select v-model="planForm.edition">
              <option value="BASIC">BASIC</option>
              <option value="PRO">PRO</option>
              <option value="ULTIMATE">ULTIMATE</option>
              <option value="INTERNAL">INTERNAL</option>
            </select>
          </label>
          <label class="field field-wide">
            <span>说明</span>
            <input v-model="planForm.description" placeholder="适用客群与边界说明" />
          </label>
          <div class="form-actions">
            <button class="btn primary" type="submit" :disabled="saving">创建套餐</button>
          </div>
        </form>
      </details>
    </section>

    <section v-if="detail" class="card">
      <details>
        <summary><h2 style="display: inline; font-size: 16px;">为 {{ detail.planCode }} 创建版本草稿</h2></summary>
        <form class="version-form" style="margin-top: 16px;" @submit.prevent="createVersion">
          <div class="form-grid">
            <label class="field">
              <span>计费周期</span>
              <select v-model="versionForm.billingCycle">
                <option value="MONTH">MONTH 按月</option>
                <option value="YEAR">YEAR 按年</option>
              </select>
            </label>
            <label class="field">
              <span>币种</span>
              <input v-model="versionForm.currency" />
            </label>
            <label class="field">
              <span>基础价（字符串金额）</span>
              <input v-model="versionForm.basePrice" />
            </label>
            <label class="field">
              <span>最小席位</span>
              <input v-model.number="versionForm.minSeats" type="number" min="0" />
            </label>
            <label class="field">
              <span>最大席位</span>
              <input v-model.number="versionForm.maxSeats" type="number" min="0" />
            </label>
            <label class="field">
              <span>生效日期</span>
              <input v-model="versionForm.effectiveFrom" type="date" />
            </label>
            <label class="field">
              <span>席位配额</span>
              <input v-model.number="versionForm.quotaSeat" type="number" min="0" />
            </label>
            <label class="field">
              <span>API QPS</span>
              <input v-model.number="versionForm.quotaApiQps" type="number" min="0" />
            </label>
            <label class="field">
              <span>存储配额 GB</span>
              <input v-model.number="versionForm.quotaStorageGb" type="number" min="0" />
            </label>
          </div>

          <h4>计量项</h4>
          <table class="compact">
            <thead>
              <tr><th>计量项</th><th>包含量</th><th>超额单价</th><th>执行策略</th><th></th></tr>
            </thead>
            <tbody>
              <tr v-for="(meter, index) in versionForm.meters" :key="index">
                <td>
                  <select v-model="meter.meterCode">
                    <option v-for="(meta, code) in METER_META" :key="code" :value="code">{{ code }}</option>
                  </select>
                </td>
                <td><input v-model="meter.includedQty" /></td>
                <td><input v-model="meter.overagePrice" /></td>
                <td>
                  <select v-model="meter.enforcement">
                    <option value="HARD">HARD</option>
                    <option value="SOFT">SOFT</option>
                    <option value="NONE">NONE</option>
                  </select>
                </td>
                <td><button class="btn small" type="button" @click="removeMeterRow(index)">删除</button></td>
              </tr>
            </tbody>
          </table>
          <button class="btn small" type="button" @click="addMeterRow">新增计量项</button>

          <h4 style="margin-top: 18px;">单元清单</h4>
          <table class="compact">
            <thead>
              <tr><th>单元编码</th><th>包含</th><th>加购单价</th><th></th></tr>
            </thead>
            <tbody>
              <tr v-for="(unit, index) in versionForm.units" :key="index">
                <td><input v-model="unit.unitCode" placeholder="P2-08" /></td>
                <td><input v-model="unit.included" type="checkbox" /></td>
                <td><input v-model="unit.addonPrice" /></td>
                <td><button class="btn small" type="button" @click="removeUnitRow(index)">删除</button></td>
              </tr>
            </tbody>
          </table>
          <button class="btn small" type="button" @click="addUnitRow">新增单元</button>

          <div class="form-actions" style="margin-top: 18px;">
            <button class="btn primary" type="submit" :disabled="saving">创建版本草稿</button>
          </div>
        </form>
      </details>
    </section>
  </AdminShell>
</template>
