<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { PageHeader } from '@fenglin/ui-admin'
import { platformBillingApi, type PlatformPackageView } from '@/api'
import { describeError } from '@/utils/error'

const rows = ref<PlatformPackageView[]>([])
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    rows.value = await platformBillingApi.packages()
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function money(value?: number) {
  return value === undefined || value === null ? '-' : Number(value).toFixed(2)
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader module="租户中台 · A-06" title="套餐管理" description="套餐月费、年费与套餐项超额单价；账单按套餐月费 + 超额用量生成。">
      <template #actions>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="套餐为平台级配置，本页只读展示；套餐项 unit_price 为超额用量单价，0 表示不按量计费。"
      style="margin-bottom: 12px"
    />

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />

    <div class="fl-card">
      <el-table :data="rows" v-loading="loading" border stripe row-key="id" empty-text="暂无套餐数据">
        <el-table-column type="expand">
          <template #default="{ row }">
            <el-table :data="row.items" border size="small" empty-text="该套餐暂无套餐项">
              <el-table-column prop="item_code" label="套餐项编码" min-width="160" />
              <el-table-column prop="item_name" label="名称" min-width="160" />
              <el-table-column prop="quota" label="包含配额" width="120" />
              <el-table-column prop="unit" label="单位" width="100" />
              <el-table-column label="超额单价" width="140">
                <template #default="{ row: item }">{{ money(item.unit_price) }}</template>
              </el-table-column>
            </el-table>
          </template>
        </el-table-column>
        <el-table-column prop="code" label="套餐编码" min-width="140" />
        <el-table-column prop="name" label="套餐名称" min-width="160" />
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="月费" width="130">
          <template #default="{ row }">{{ money(row.price_month) }} {{ row.currency }}</template>
        </el-table-column>
        <el-table-column label="年费" width="130">
          <template #default="{ row }">{{ money(row.price_year) }} {{ row.currency }}</template>
        </el-table-column>
        <el-table-column label="套餐项" width="100">
          <template #default="{ row }">{{ row.items.length }}</template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="220" show-overflow-tooltip />
      </el-table>
    </div>
  </div>
</template>
