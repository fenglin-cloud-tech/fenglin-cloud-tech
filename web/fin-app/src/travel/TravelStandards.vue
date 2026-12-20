<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { overStandardInfo } from './actions'
import {
  TRAVEL_CITY_TIERS,
  TRAVEL_FLIGHT_CLASSES,
  TRAVEL_LEVELS,
  travelFlightClassLabel,
  travelLevelLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref({ items: [], total: 0, loading: true, error: '' })
const filters = ref({ level: 'ALL', cityTier: 'ALL' })
const check = ref({ level: 'P4', cityTier: 'A', hotelPrice: 900, flightClass: 'ECONOMY' })

const rows = computed(() => data.value.items || [])

const currentStandard = computed(() =>
  rows.value.find(item => item.level === check.value.level && item.cityTier === check.value.cityTier) || null)

const checkResult = computed(() => {
  if (!currentStandard.value) {
    return null
  }
  return overStandardInfo(currentStandard.value, {
    hotelPrice: check.value.hotelPrice,
    flightClass: check.value.flightClass
  })
})

async function load() {
  data.value = { ...data.value, loading: true, error: '' }
  try {
    const result = await props.client.travelStandards(filters.value)
    data.value = {
      items: result?.items || [],
      total: result?.total || 0,
      version: result?.version || '',
      updatedAt: result?.updatedAt || '',
      loading: false,
      error: ''
    }
  } catch (e) {
    data.value = { ...data.value, loading: false, error: e.message || '差旅标准加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { level: 'ALL', cityTier: 'ALL' }
  load()
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <div class="fin-dash-grid">
      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>差旅标准对照</h3>
            <p class="fin-muted">
              {{ data.version || '差旅费用标准' }} · 按职级与城市类别定义住宿、伙食、市内交通与舱位上限。
            </p>
          </div>
          <span class="fin-badge tone-info">{{ data.total }} 条标准</span>
        </div>

        <div class="fin-filter-grid fin-voucher-filter">
          <label class="fin-field">
            <span>职级</span>
            <select v-model="filters.level" aria-label="按职级筛选标准">
              <option value="ALL">全部职级</option>
              <option v-for="item in TRAVEL_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>城市类别</span>
            <select v-model="filters.cityTier" aria-label="按城市类别筛选标准">
              <option value="ALL">全部城市</option>
              <option v-for="item in TRAVEL_CITY_TIERS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <div class="fin-filter-actions">
            <button class="fin-btn primary" type="button" @click="search">查询</button>
            <button class="fin-btn" type="button" @click="reset">重置</button>
          </div>
        </div>

        <StatusState v-if="data.loading" state="loading" title="正在加载差旅标准…" />
        <StatusState v-else-if="data.error" state="error" title="差旅标准加载失败" :description="data.error" @retry="load" />
        <StatusState v-else-if="!rows.length" state="empty" title="没有符合条件的差旅标准" description="调整职级或城市类别后重试。" />
        <div v-else class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>职级</th>
                <th>城市类别</th>
                <th class="right">住宿上限 / 晚</th>
                <th class="right">伙食补助 / 天</th>
                <th class="right">市内交通 / 天</th>
                <th>舱位标准</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in rows" :key="item.id">
                <td><span class="fin-cell-main">{{ travelLevelLabel(item.level) }}</span></td>
                <td>{{ item.cityTier }} 类</td>
                <td class="right fin-num">{{ money(item.hotelLimit) }}</td>
                <td class="right fin-num">{{ money(item.mealAllowance) }}</td>
                <td class="right fin-num">{{ money(item.localTransport) }}</td>
                <td>{{ travelFlightClassLabel(item.flightClass) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="fin-muted" style="margin-top: 10px;">标准版本生效日期：{{ data.updatedAt || '2026-01-01' }}；超标需在申请中说明理由并由审批人确认。</p>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>标准速查</h3>
            <p class="fin-muted">按职级与城市快速校验住宿与舱位是否超标。</p>
          </div>
          <span class="fin-badge" :class="checkResult?.over ? 'tone-danger' : 'tone-ok'">
            {{ checkResult?.over ? '超出标准' : '标准内' }}
          </span>
        </div>
        <div class="fin-form-grid">
          <label class="fin-field">
            <span>职级</span>
            <select v-model="check.level" aria-label="速查职级">
              <option v-for="item in TRAVEL_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>城市类别</span>
            <select v-model="check.cityTier" aria-label="速查城市类别">
              <option v-for="item in TRAVEL_CITY_TIERS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>住宿单价（元 / 晚）</span>
            <input v-model.number="check.hotelPrice" type="number" min="0" step="50" aria-label="住宿单价" />
          </label>
          <label class="fin-field">
            <span>计划舱位</span>
            <select v-model="check.flightClass" aria-label="计划舱位">
              <option v-for="item in TRAVEL_FLIGHT_CLASSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
        </div>
        <template v-if="currentStandard && checkResult">
          <dl class="fin-standard-check">
            <div>
              <dt>住宿上限</dt>
              <dd>{{ money(currentStandard.hotelLimit) }} 元 / 晚</dd>
            </div>
            <div>
              <dt>伙食补助</dt>
              <dd>{{ money(currentStandard.mealAllowance) }} 元 / 天</dd>
            </div>
            <div>
              <dt>市内交通</dt>
              <dd>{{ money(currentStandard.localTransport) }} 元 / 天</dd>
            </div>
            <div>
              <dt>舱位标准</dt>
              <dd>{{ travelFlightClassLabel(currentStandard.flightClass) }}</dd>
            </div>
          </dl>
          <p v-if="checkResult.hotelOver" class="fin-form-error">
            住宿单价超出标准 {{ money(checkResult.hotelDiff) }} 元 / 晚，需提交超标说明。
          </p>
          <p v-if="checkResult.classOver" class="fin-form-error">
            所选舱位高于职级标准（{{ travelFlightClassLabel(currentStandard.flightClass) }}），需审批人特批。
          </p>
          <p v-if="!checkResult.over" class="fin-muted">当前测算在差旅标准范围内，可直接预订。</p>
        </template>
        <StatusState v-else state="empty" title="缺少对应标准" description="请选择其他职级或城市类别。" />
      </section>
    </div>
  </div>
</template>
