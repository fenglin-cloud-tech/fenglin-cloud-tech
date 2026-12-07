<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { GapNotice, PageHeader } from '@fenglin/ui-admin'
import { financeApi, type FinanceCarbonActivity } from '@fenglin/api-client'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const auth = useAuthStore()
const activities = ref<FinanceCarbonActivity[]>([])
const loading = ref(false)
const error = ref('')
const saving = ref(false)
const dialogVisible = ref(false)
const periodCode = ref('')
const editingId = ref<string | null>(null)

const gapItems = [
  '待核验（SUBMITTED）碳活动可修改或撤销；已核验或已锁定的活动不可再改。',
  '排放因子列表 /carbon/factors 需要 biz:finance:carbon:calculate，员工端不提供因子下拉，由后端按 scope + activity_type 自动匹配因子。',
  '证据附件已支持直接上传文件中台（可选），upload 返回的 file_id 写入 evidence_file_id。',
]

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  SUBMITTED: '待核验',
  VERIFIED: '已核验',
  LOCKED: '已锁定',
  REJECTED: '已驳回',
  WITHDRAWN: '已撤销',
}

function statusLabel(value?: string) {
  return value ? statusLabels[value] ?? value : '-'
}

function statusType(value?: string) {
  if (value === 'VERIFIED' || value === 'LOCKED') return 'success'
  if (value === 'REJECTED') return 'danger'
  if (value === 'SUBMITTED') return 'warning'
  return 'info'
}

// 活动数据量不是金额，但同样按千分位 + 两位小数展示，避免 12345.6000 直出。
function qty(value?: string | number | null) {
  if (value === undefined || value === null || value === '') return '-'
  const num = Number(value)
  return Number.isNaN(num) ? String(value) : num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

const today = new Date().toISOString().slice(0, 10)
const form = reactive({
  activity_type: 'ELECTRICITY',
  scope: 'SCOPE2',
  activity_date: today,
  amount: '',
  unit: 'kWh',
  data_source: '',
  evidence_file_id: undefined as string | undefined,
  evidence_file_name: '',
})

async function loadActivities() {
  loading.value = true
  error.value = ''
  try {
    activities.value = await financeApi.carbon.myActivities({
      periodCode: periodCode.value || undefined,
      page: 1,
      size: 50,
    })
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.activity_type = 'ELECTRICITY'
  form.scope = 'SCOPE2'
  form.activity_date = today
  form.amount = ''
  form.unit = 'kWh'
  form.data_source = ''
  form.evidence_file_id = undefined
  form.evidence_file_name = ''
  dialogVisible.value = true
}

function openEdit(row: FinanceCarbonActivity) {
  editingId.value = String(row.id)
  form.activity_type = row.activity_type
  form.scope = row.scope
  form.activity_date = row.activity_date
  form.amount = String(row.amount)
  form.unit = row.unit
  form.data_source = row.data_source ?? ''
  form.evidence_file_id = row.evidence_file_id ?? undefined
  form.evidence_file_name = row.evidence_file_id ? '已上传证据附件' : ''
  dialogVisible.value = true
}

async function uploadEvidence(file: { raw?: File }) {
  if (!file.raw) return
  try {
    const uploaded = await financeApi.carbon.uploadAttachment(file.raw)
    form.evidence_file_id = uploaded.file_id
    form.evidence_file_name = uploaded.file_name
    ElMessage.success('证据附件已上传')
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function handleSubmit() {
  if (!form.amount || Number(form.amount) <= 0) {
    ElMessage.warning('请填写活动数据量')
    return
  }
  saving.value = true
  try {
    const body = {
      activity_type: form.activity_type,
      scope: form.scope,
      activity_date: form.activity_date,
      amount: form.amount,
      unit: form.unit,
      data_source: form.data_source || undefined,
      evidence_file_id: form.evidence_file_id || undefined,
    }
    if (editingId.value) {
      await financeApi.carbon.updateActivity(editingId.value, body)
      ElMessage.success('碳活动已修改')
    } else {
      await financeApi.carbon.createActivity(body)
      ElMessage.success('碳活动已提交')
    }
    dialogVisible.value = false
    form.amount = ''
    form.data_source = ''
    await loadActivities()
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    saving.value = false
  }
}

async function handleWithdraw(row: FinanceCarbonActivity) {
  try {
    await ElMessageBox.confirm(`确认撤销 ${row.activity_no}？`, '撤销碳活动', { type: 'warning' })
  } catch {
    return
  }
  try {
    await financeApi.carbon.withdrawActivity(row.id)
    ElMessage.success('碳活动已撤销')
    await loadActivities()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

onMounted(loadActivities)
</script>

<template>
  <div>
    <PageHeader module="云财 Finance" title="碳活动填报" description="提交能源/差旅等活动数据并查看核验状态；数据直接来自碳活动接口。" />

    <GapNotice :items="gapItems" />

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />

    <el-card shadow="never">
      <div class="fl-toolbar">
        <el-button type="primary" @click="openCreate">填报活动数据</el-button>
        <el-input v-model="periodCode" placeholder="期间，如 202611" style="width: 160px" clearable />
        <el-button :loading="loading" @click="loadActivities">查询</el-button>
        <span class="fl-muted">{{ auth.displayName }}</span>
      </div>

      <div v-loading="loading">
        <el-empty v-if="!activities.length && !error" description="暂无碳活动记录" :image-size="80" />
        <el-table v-else :data="activities" border stripe>
          <el-table-column prop="activity_no" label="活动单号" width="180" />
          <el-table-column prop="activity_type" label="活动类型" width="140" />
          <el-table-column prop="scope" label="范围" width="100" />
          <el-table-column prop="activity_date" label="活动日期" width="120" />
          <el-table-column prop="period_code" label="期间" width="100" />
          <el-table-column label="数据量" width="150" align="right">
            <template #default="{ row }">{{ qty(row.amount) }} {{ row.unit }}</template>
          </el-table-column>
          <el-table-column prop="data_source" label="数据来源" min-width="140" />
          <el-table-column label="证据附件" width="110">
            <template #default="{ row }">
              <el-tag v-if="row.evidence_file_id" size="small" type="info">已上传</el-tag>
              <span v-else class="fl-muted">-</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'SUBMITTED'">
                <el-button link type="primary" @click="openEdit(row)">修改</el-button>
                <el-button link type="danger" @click="handleWithdraw(row)">撤销</el-button>
              </template>
              <span v-else class="fl-muted">-</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '修改碳活动' : '填报碳活动'" width="520px" destroy-on-close>
      <el-form label-width="88px">
        <el-form-item label="活动类型">
          <el-select v-model="form.activity_type" filterable allow-create style="width: 100%">
            <el-option label="外购电力" value="ELECTRICITY" />
            <el-option label="天然气" value="NATURAL_GAS" />
            <el-option label="汽油" value="GASOLINE" />
            <el-option label="柴油" value="DIESEL" />
            <el-option label="差旅-飞机" value="FLIGHT" />
            <el-option label="办公纸张" value="PAPER" />
          </el-select>
        </el-form-item>
        <el-form-item label="排放范围">
          <el-select v-model="form.scope" style="width: 100%">
            <el-option label="范围一（直接排放）" value="SCOPE1" />
            <el-option label="范围二（间接能源）" value="SCOPE2" />
            <el-option label="范围三（价值链）" value="SCOPE3" />
          </el-select>
        </el-form-item>
        <el-form-item label="活动日期">
          <el-date-picker v-model="form.activity_date" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="数据量">
          <el-input v-model="form.amount" placeholder="例如 1200">
            <template #append>
              <el-input v-model="form.unit" style="width: 80px" />
            </template>
          </el-input>
        </el-form-item>
        <el-form-item label="数据来源">
          <el-input v-model="form.data_source" placeholder="例如 电费单 / 差旅平台导出" />
        </el-form-item>
        <el-form-item label="证据附件">
          <el-upload :auto-upload="false" :show-file-list="false" :on-change="uploadEvidence">
            <el-button>上传附件</el-button>
          </el-upload>
          <span v-if="form.evidence_file_name" class="fl-muted" style="margin-left: 8px">
            {{ form.evidence_file_name }}
            <el-button
              link
              type="danger"
              @click="form.evidence_file_id = undefined; form.evidence_file_name = ''"
            >
              移除
            </el-button>
          </span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSubmit">{{ editingId ? '保存' : '提交' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
