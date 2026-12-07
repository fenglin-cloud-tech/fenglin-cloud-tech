<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { PageHeader } from '@fenglin/ui-admin'
import { platformBillingApi, tenantApi, type PlatformMeteringView, type TenantView } from '@/api'
import { describeError } from '@/utils/error'

const route = useRoute()
const tenants = ref<TenantView[]>([])
const rows = ref<PlatformMeteringView[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const dateRange = ref<[string, string] | null>(null)

const query = reactive({
  tenantId: '' as string | number,
  metricCode: '',
  page: 1,
  size: 20,
})

async function loadTenants() {
  try {
    const result = await tenantApi.list({ page: 1, size: 200 })
    tenants.value = result.records
    const target = route.query.tenantId
    if (target && tenants.value.some((tenant) => String(tenant.id) === String(target))) {
      query.tenantId = String(target)
    } else if (!query.tenantId && tenants.value.length) {
      query.tenantId = tenants.value[0].id
    }
  } catch (err) {
    error.value = describeError(err)
  }
}

function rangeParams() {
  if (!dateRange.value) return {}
  const [start, end] = dateRange.value
  const from = new Date(`${start}T00:00:00`).toISOString()
  const to = new Date(new Date(`${end}T00:00:00`).getTime() + 24 * 60 * 60 * 1000).toISOString()
  return { from, to }
}

async function load() {
  if (!query.tenantId) {
    rows.value = []
    total.value = 0
    return
  }
  loading.value = true
  error.value = ''
  try {
    const result = await platformBillingApi.metering({
      tenantId: query.tenantId,
      metricCode: query.metricCode || undefined,
      page: query.page,
      size: query.size,
      ...rangeParams(),
    })
    rows.value = result.records
    total.value = result.total
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function reset() {
  query.metricCode = ''
  query.page = 1
  dateRange.value = null
  void load()
}

onMounted(async () => {
  await loadTenants()
  await load()
})
</script>

<template>
  <div>
    <PageHeader module="租户中台 · A-08" title="计量与配额" description="按租户查看计量明细；出账时按账期汇总用量并计算套餐超额费用。">
      <template #actions>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <div class="fl-card">
      <div class="fl-toolbar">
        <el-select
          v-model="query.tenantId"
          placeholder="选择租户"
          filterable
          style="width: 260px"
          @change="query.page = 1; load()"
        >
          <el-option
            v-for="tenant in tenants"
            :key="tenant.id"
            :label="`${tenant.name}（${tenant.code}）`"
            :value="tenant.id"
          />
        </el-select>
        <el-input v-model="query.metricCode" placeholder="计量指标码" clearable style="width: 180px" @keyup.enter="query.page = 1; load()" />
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 260px"
        />
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <el-alert
        v-if="!tenants.length && !error"
        type="info"
        :closable="false"
        show-icon
        title="暂无可选租户"
        description="当前账号没有可见租户，或尚未开通租户。"
        style="margin-bottom: 12px"
      />
      <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />

      <el-table :data="rows" v-loading="loading" border stripe empty-text="该租户在所选条件下暂无计量数据">
        <el-table-column prop="metric_code" label="计量指标" min-width="160" />
        <el-table-column label="用量" width="160">
          <template #default="{ row }">{{ Number(row.quantity).toFixed(4) }}</template>
        </el-table-column>
        <el-table-column prop="source_type" label="来源类型" width="130" />
        <el-table-column prop="source_id" label="来源单据" min-width="160" />
        <el-table-column label="发生时间" width="200">
          <template #default="{ row }">{{ row.occurred_at ? new Date(row.occurred_at).toLocaleString() : '-' }}</template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        style="margin-top: 16px; justify-content: flex-end"
        @change="load"
      />
    </div>
  </div>
</template>
