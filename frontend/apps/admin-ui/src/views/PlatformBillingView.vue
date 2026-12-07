<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PageHeader, GapNotice } from '@fenglin/ui-admin'
import {
  ApiError,
  platformBillingApi,
  tenantApi,
  type PlatformBillView,
  type TenantView,
} from '@/api'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const auth = useAuthStore()
const route = useRoute()
const canManage = auth.can('platform:tenant:manage')

const tenants = ref<TenantView[]>([])
const rows = ref<PlatformBillView[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')

const query = reactive({
  tenantId: '' as string | number,
  period: new Date().toISOString().slice(0, 7),
  status: '',
  page: 1,
  size: 20,
})

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<PlatformBillView | null>(null)

const paymentVisible = ref(false)
const paymentSubmitting = ref(false)
const paymentError = ref('')
const paymentForm = reactive({
  amount: 0,
  method: 'BANK_TRANSFER',
  paid_at: '',
  remark: '',
})

const invoiceVisible = ref(false)
const invoiceSubmitting = ref(false)
const invoiceError = ref('')
const invoiceStatus = ref('NOT_ISSUED')

async function loadTenants(preferred?: string | number) {
  try {
    const result = await tenantApi.list({ page: 1, size: 200 })
    tenants.value = result.records
    const target = preferred ?? route.query.tenantId
    if (target && tenants.value.some((tenant) => String(tenant.id) === String(target))) {
      query.tenantId = String(target)
    } else if (!query.tenantId && tenants.value.length) {
      query.tenantId = tenants.value[0].id
    }
  } catch (err) {
    error.value = describeError(err)
  }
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
    const result = await platformBillingApi.bills({
      tenantId: query.tenantId,
      period: query.period || undefined,
      status: query.status || undefined,
      page: query.page,
      size: query.size,
    })
    rows.value = result.records
    total.value = result.total
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

async function generate(force = false) {
  if (!query.tenantId) {
    ElMessage.warning('请先选择租户')
    return
  }
  if (!query.period) {
    ElMessage.warning('请选择账期')
    return
  }
  try {
    await ElMessageBox.confirm(
      force
        ? `将按 ${query.period} 重新计算账单，已有缴费记录的账单不可重算。是否继续？`
        : `将按 ${query.period} 生成本期账单，套餐月费 + 超额用量。是否继续？`,
      force ? '重算账单' : '生成账单',
      { confirmButtonText: '确定', cancelButtonText: '取消' },
    )
    const bill = await platformBillingApi.generate({
      tenant_id: query.tenantId,
      period: query.period,
      force,
    })
    ElMessage.success(`账单 ${bill.bill_no} 已生成，金额 ${money(bill.amount)} ${bill.currency}`)
    await load()
    await openDetail(bill)
  } catch (err) {
    if (err === 'cancel' || err === 'close') return
    if (!force && err instanceof ApiError && err.status === 409) {
      try {
        await ElMessageBox.confirm('该账期账单已存在，是否重算？', '账单已存在', {
          confirmButtonText: '重算',
          cancelButtonText: '取消',
        })
        await generate(true)
      } catch (inner) {
        if (inner !== 'cancel' && inner !== 'close') ElMessage.error(describeError(inner))
      }
      return
    }
    ElMessage.error(describeError(err))
  }
}

async function openDetail(row: PlatformBillView) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = row
  try {
    detail.value = await platformBillingApi.bill(row.id, row.tenant_id)
  } catch (err) {
    ElMessage.warning(describeError(err))
  } finally {
    detailLoading.value = false
  }
}

function openPayment() {
  if (!detail.value) return
  paymentVisible.value = true
  paymentError.value = ''
  paymentForm.amount = Number(detail.value.outstanding_amount)
  paymentForm.method = 'BANK_TRANSFER'
  paymentForm.paid_at = new Date().toISOString().slice(0, 19).replace('T', ' ')
  paymentForm.remark = ''
}

async function submitPayment() {
  if (!detail.value) return
  if (!paymentForm.amount || paymentForm.amount <= 0) {
    paymentError.value = '缴费金额必须大于 0'
    return
  }
  paymentSubmitting.value = true
  paymentError.value = ''
  try {
    const paidAt = paymentForm.paid_at ? new Date(paymentForm.paid_at).toISOString() : undefined
    detail.value = await platformBillingApi.registerPayment(detail.value.id, {
      tenant_id: detail.value.tenant_id,
      amount: paymentForm.amount,
      method: paymentForm.method,
      paid_at: paidAt,
      remark: paymentForm.remark || undefined,
    })
    paymentVisible.value = false
    ElMessage.success('缴费登记成功')
    await load()
  } catch (err) {
    paymentError.value = describeError(err)
  } finally {
    paymentSubmitting.value = false
  }
}

function openInvoice() {
  if (!detail.value) return
  invoiceVisible.value = true
  invoiceError.value = ''
  invoiceStatus.value = detail.value.invoice_status
}

async function submitInvoice() {
  if (!detail.value) return
  invoiceSubmitting.value = true
  invoiceError.value = ''
  try {
    detail.value = await platformBillingApi.updateInvoiceStatus(detail.value.id, {
      tenant_id: detail.value.tenant_id,
      invoice_status: invoiceStatus.value,
    })
    invoiceVisible.value = false
    ElMessage.success('发票状态已更新')
    await load()
  } catch (err) {
    invoiceError.value = describeError(err)
  } finally {
    invoiceSubmitting.value = false
  }
}

async function exportBills() {
  if (!query.tenantId) {
    ElMessage.warning('请先选择租户')
    return
  }
  try {
    await platformBillingApi.exportBills({
      tenantId: query.tenantId,
      period: query.period || undefined,
      status: query.status || undefined,
    })
    ElMessage.success('账单已导出')
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function money(value?: number) {
  return value === undefined || value === null ? '-' : Number(value).toFixed(2)
}

function statusType(status: string) {
  if (status === 'PAID') return 'success'
  if (status === 'PARTIAL' || status === 'PENDING') return 'warning'
  return 'info'
}

function invoiceText(status: string) {
  return { NOT_ISSUED: '未开票', ISSUED: '已开票', VOID: '作废' }[status] ?? status
}

onMounted(async () => {
  await loadTenants()
  await load()
})
</script>

<template>
  <div>
    <PageHeader module="租户中台 · A-07" title="订阅与账单" description="账期出账、重算、账单查询、缴费登记、发票状态与 CSV 导出。">
      <template #actions>
        <el-button v-perm="'platform:tenant:manage'" type="primary" @click="generate(false)">生成账单</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <GapNotice
      :items="[
        '出账口径：套餐月费（hub_package.price_month）+ 套餐项超额用量 × unit_price；账期按 UTC 自然月切分。',
        '已支付或已有缴费记录的账单不可重算；缴费累计达到应付金额后账单转为 PAID。',
        '当前账号写权限：' + (canManage ? 'platform:tenant:manage 已具备' : '缺少 platform:tenant:manage（生成/缴费/发票将返回 403）'),
      ]"
    />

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
        <el-date-picker
          v-model="query.period"
          type="month"
          value-format="YYYY-MM"
          placeholder="账期"
          style="width: 140px"
        />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="PENDING" value="PENDING" />
          <el-option label="PARTIAL" value="PARTIAL" />
          <el-option label="PAID" value="PAID" />
          <el-option label="VOID" value="VOID" />
        </el-select>
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
        <el-button @click="query.status = ''; query.page = 1; load()">重置</el-button>
        <el-button @click="exportBills">导出 CSV</el-button>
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

      <el-table :data="rows" v-loading="loading" border stripe empty-text="该租户在所选账期暂无账单">
        <el-table-column prop="bill_no" label="账单号" min-width="200" />
        <el-table-column prop="period" label="账期" width="100" />
        <el-table-column label="应付金额" width="130">
          <template #default="{ row }">{{ money(row.amount) }} {{ row.currency }}</template>
        </el-table-column>
        <el-table-column label="已缴" width="120">
          <template #default="{ row }">{{ money(row.paid_amount) }}</template>
        </el-table-column>
        <el-table-column label="未缴" width="120">
          <template #default="{ row }">{{ money(row.outstanding_amount) }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发票" width="100">
          <template #default="{ row }">{{ invoiceText(row.invoice_status) }}</template>
        </el-table-column>
        <el-table-column label="到期时间" width="180">
          <template #default="{ row }">{{ row.due_at ? new Date(row.due_at).toLocaleDateString() : '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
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

    <el-drawer v-model="detailVisible" title="账单详情" size="680px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="fl-toolbar" style="margin-bottom: 12px">
            <el-button v-perm="'platform:tenant:manage'" type="primary" plain @click="openPayment">缴费登记</el-button>
            <el-button v-perm="'platform:tenant:manage'" plain @click="openInvoice">更新发票状态</el-button>
          </div>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="账单号">{{ detail.bill_no }}</el-descriptions-item>
            <el-descriptions-item label="账期">{{ detail.period }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ detail.status }}</el-descriptions-item>
            <el-descriptions-item label="发票状态">{{ invoiceText(detail.invoice_status) }}</el-descriptions-item>
            <el-descriptions-item label="应付金额">{{ money(detail.amount) }} {{ detail.currency }}</el-descriptions-item>
            <el-descriptions-item label="未缴金额">{{ money(detail.outstanding_amount) }}</el-descriptions-item>
            <el-descriptions-item label="到期时间">
              {{ detail.due_at ? new Date(detail.due_at).toLocaleString() : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="缴费时间">
              {{ detail.paid_at ? new Date(detail.paid_at).toLocaleString() : '-' }}
            </el-descriptions-item>
          </el-descriptions>

          <h4 style="margin: 20px 0 8px">账单明细</h4>
          <el-table :data="detail.items" border size="small" empty-text="暂无账单明细">
            <el-table-column prop="item_code" label="项目编码" min-width="140" />
            <el-table-column prop="item_name" label="项目名称" min-width="160" />
            <el-table-column label="数量" width="120">
              <template #default="{ row }">{{ Number(row.quantity).toFixed(4) }}</template>
            </el-table-column>
            <el-table-column label="单价" width="120">
              <template #default="{ row }">{{ money(row.unit_price) }}</template>
            </el-table-column>
            <el-table-column label="金额" width="120">
              <template #default="{ row }">{{ money(row.amount) }}</template>
            </el-table-column>
          </el-table>

          <h4 style="margin: 20px 0 8px">缴费记录</h4>
          <el-table :data="detail.payments" border size="small" empty-text="暂无缴费记录">
            <el-table-column prop="payment_no" label="缴费单号" min-width="200" />
            <el-table-column label="金额" width="120">
              <template #default="{ row }">{{ money(row.amount) }}</template>
            </el-table-column>
            <el-table-column prop="method" label="方式" width="130" />
            <el-table-column label="缴费时间" width="180">
              <template #default="{ row }">{{ row.paid_at ? new Date(row.paid_at).toLocaleString() : '-' }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
          </el-table>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="paymentVisible" title="缴费登记" width="480px">
      <el-alert v-if="paymentError" type="error" :closable="false" show-icon :title="paymentError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="缴费金额" required>
          <el-input-number v-model="paymentForm.amount" :min="0.01" :precision="2" :step="100" style="width: 100%" />
        </el-form-item>
        <el-form-item label="缴费方式">
          <el-select v-model="paymentForm.method" style="width: 100%">
            <el-option label="银行转账" value="BANK_TRANSFER" />
            <el-option label="现金" value="CASH" />
            <el-option label="在线支付" value="ONLINE" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="缴费时间">
          <el-date-picker
            v-model="paymentForm.paid_at"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="默认当前时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="paymentForm.remark" type="textarea" :rows="2" maxlength="512" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="paymentVisible = false">取消</el-button>
        <el-button type="primary" :loading="paymentSubmitting" @click="submitPayment">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="invoiceVisible" title="更新发票状态" width="400px">
      <el-alert v-if="invoiceError" type="error" :closable="false" show-icon :title="invoiceError" style="margin-bottom: 12px" />
      <el-select v-model="invoiceStatus" style="width: 100%">
        <el-option label="未开票" value="NOT_ISSUED" />
        <el-option label="已开票" value="ISSUED" />
        <el-option label="作废" value="VOID" />
      </el-select>
      <template #footer>
        <el-button @click="invoiceVisible = false">取消</el-button>
        <el-button type="primary" :loading="invoiceSubmitting" @click="submitInvoice">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
