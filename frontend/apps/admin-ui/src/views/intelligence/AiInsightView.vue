<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { GapNotice, PageHeader, ID_COLUMN_WIDTH, formatDateTime } from '@fenglin/ui-admin'
import { intelligenceApi, type AiRecord } from '@fenglin/api-client'
import { describeError } from '@/utils/error'

const tasks = ref<AiRecord[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const page = ref(1)
const size = ref(20)

const createVisible = ref(false)
const createSaving = ref(false)
const createError = ref('')
const form = reactive({
  name: '',
  target_type: 'METRIC',
  target_id: '',
  trigger_type: 'MANUAL',
  cron_expr: '',
  ruleText: '',
})

const resultsVisible = ref(false)
const resultsLoading = ref(false)
const resultsError = ref('')
const results = ref<AiRecord[]>([])
const resultsTask = ref<AiRecord | null>(null)

const attrForm = reactive({ metric_id: '', dimension_field: '', algorithm: 'CONTRIBUTION' })
const attrLoading = ref(false)
const attrError = ref('')
const attrResult = ref<AiRecord | null>(null)
const historyLoading = ref(false)
const historyError = ref('')
const attributions = ref<AiRecord[]>([])

const exportForm = reactive({ report_type: '', metric_id: '', format: 'XLSX' })
const exportLoading = ref(false)
const exportError = ref('')
const exportResult = ref<AiRecord | null>(null)

const gapItems = [
  '洞察结果为同步计算，接口没有异步任务状态轮询，运行完成后直接读取结果。',
  '洞察结果支持 CSV 文件下载（GET /insight-tasks/{id}/results/export，Content-Disposition 附件）；通用报表导出未接入平台报表服务（缺少报表定义映射），提交会返回明确的未接入错误。',
  '任务列表与结果要求 ai:bi:view；创建与运行要求 ai:bi:insight:run；归因计算要求 ai:bi:attribution:run；导出要求 ai:bi:export；订阅修改与取消要求 ai:bi:insight:subscribe。',
]

const subscriptions = ref<AiRecord[]>([])
const subLoading = ref(false)
const subError = ref('')
const subVisible = ref(false)
const subSaving = ref(false)
const subFormError = ref('')
const subForm = reactive({
  id: undefined as string | undefined,
  task_id: '',
  channels: 'STATION',
  receivers: '',
  frequency: 'DAILY',
})

async function loadSubscriptions() {
  subLoading.value = true
  subError.value = ''
  try {
    subscriptions.value = await intelligenceApi.insight.subscriptions(50)
  } catch (err) {
    subscriptions.value = []
    subError.value = describeError(err)
  } finally {
    subLoading.value = false
  }
}

function openSubscription(row?: AiRecord) {
  subFormError.value = ''
  subForm.id = row?.id
  subForm.task_id = row ? String(row.task_id ?? '') : ''
  subForm.channels = row?.channels ?? 'STATION'
  subForm.receivers = row?.receivers ?? ''
  subForm.frequency = row?.frequency ?? 'DAILY'
  subVisible.value = true
}

async function submitSubscription() {
  subFormError.value = ''
  if (!subForm.id && !subForm.task_id.trim()) {
    subFormError.value = '任务 ID 为必填项'
    return
  }
  if (!subForm.channels.trim()) {
    subFormError.value = '通知渠道不能为空'
    return
  }
  subSaving.value = true
  try {
    const body = {
      channels: subForm.channels.trim(),
      receivers: subForm.receivers.trim() || undefined,
      frequency: subForm.frequency,
    }
    if (subForm.id) {
      await intelligenceApi.insight.updateSubscription(subForm.id, body)
      ElMessage.success('订阅已更新')
    } else {
      await intelligenceApi.insight.subscribe({ task_id: subForm.task_id.trim(), ...body })
      ElMessage.success('订阅已创建')
    }
    subVisible.value = false
    await loadSubscriptions()
  } catch (err) {
    subFormError.value = describeError(err)
  } finally {
    subSaving.value = false
  }
}

async function cancelSubscription(row: AiRecord) {
  try {
    await ElMessageBox.confirm(`确认取消任务 ${row.task_id} 的订阅？`, '取消订阅', { type: 'warning' })
  } catch {
    return
  }
  try {
    await intelligenceApi.insight.cancelSubscription(row.id)
    ElMessage.success('订阅已取消')
    await loadSubscriptions()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function subscribeTask(row: AiRecord) {
  openSubscription()
  subForm.task_id = String(row.id)
}

const exportingCsv = ref(false)

async function downloadCsv(row: AiRecord) {
  exportingCsv.value = true
  try {
    await intelligenceApi.insight.exportCsv(row.id)
    ElMessage.success('CSV 已开始下载')
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    exportingCsv.value = false
  }
}

const attrRows = computed<AiRecord[]>(() => attributions.value)

async function loadTasks() {
  loading.value = true
  error.value = ''
  try {
    const result = await intelligenceApi.insight.tasks({ page: page.value, size: size.value })
    tasks.value = result.records ?? []
    total.value = result.total ?? 0
  } catch (err) {
    tasks.value = []
    total.value = 0
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  createError.value = ''
  form.name = ''
  form.target_type = 'METRIC'
  form.target_id = ''
  form.trigger_type = 'MANUAL'
  form.cron_expr = ''
  form.ruleText = ''
  createVisible.value = true
}

async function submitCreate() {
  createError.value = ''
  if (!form.name.trim() || !form.target_id.trim()) {
    createError.value = '名称与目标 ID 为必填项'
    return
  }
  let rule: AiRecord | undefined
  try {
    rule = form.ruleText.trim() ? (JSON.parse(form.ruleText) as AiRecord) : undefined
  } catch {
    createError.value = '规则 JSON 不合法'
    return
  }
  createSaving.value = true
  try {
    await intelligenceApi.insight.createTask({
      name: form.name.trim(),
      target_type: form.target_type,
      target_id: form.target_id,
      trigger_type: form.trigger_type,
      cron_expr: form.cron_expr.trim() || undefined,
      rule,
    })
    ElMessage.success('洞察任务已创建')
    createVisible.value = false
    page.value = 1
    await loadTasks()
  } catch (err) {
    createError.value = describeError(err)
  } finally {
    createSaving.value = false
  }
}

async function runTask(row: AiRecord) {
  try {
    const result = await intelligenceApi.insight.runTask(row.id)
    ElMessage.success(`任务已运行：${result?.anomaly_type ?? '完成'}`)
    await loadTasks()
    await openResults(row)
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function openResults(row: AiRecord) {
  resultsTask.value = row
  resultsVisible.value = true
  results.value = []
  resultsError.value = ''
  resultsLoading.value = true
  try {
    results.value = await intelligenceApi.insight.results(row.id)
  } catch (err) {
    resultsError.value = describeError(err)
  } finally {
    resultsLoading.value = false
  }
}

async function runAttribution() {
  attrError.value = ''
  if (!attrForm.metric_id || !attrForm.dimension_field.trim()) {
    attrError.value = '指标 ID 与归因维度字段为必填项'
    return
  }
  attrLoading.value = true
  attrResult.value = null
  try {
    attrResult.value = await intelligenceApi.insight.attribution({
      metric_id: attrForm.metric_id,
      dimension_field: attrForm.dimension_field.trim(),
      algorithm: attrForm.algorithm,
    })
    ElMessage.success('归因已提交')
  } catch (err) {
    attrError.value = describeError(err)
  } finally {
    attrLoading.value = false
  }
}

async function loadAttributions() {
  historyError.value = ''
  if (!attrForm.metric_id) {
    historyError.value = '请先填写指标 ID'
    return
  }
  historyLoading.value = true
  try {
    attributions.value = await intelligenceApi.insight.attributions(attrForm.metric_id, 20)
  } catch (err) {
    attributions.value = []
    historyError.value = describeError(err)
  } finally {
    historyLoading.value = false
  }
}

async function submitExport() {
  exportError.value = ''
  exportLoading.value = true
  exportResult.value = null
  try {
    exportResult.value = await intelligenceApi.insight.exportReport({
      report_type: exportForm.report_type.trim() || undefined,
      metric_id: exportForm.metric_id ? exportForm.metric_id : undefined,
      format: exportForm.format,
    })
    ElMessage.success('导出请求已提交')
  } catch (err) {
    exportError.value = describeError(err)
  } finally {
    exportLoading.value = false
  }
}

function changePage(next: number) {
  page.value = next
  loadTasks()
}

onMounted(() => {
  void loadTasks()
  void loadSubscriptions()
})
</script>

<template>
  <div>
    <PageHeader
      module="云智 Intelligence"
      title="自动洞察与归因"
      description="洞察任务、运行结果、归因分析与报表导出；数据来自 /api/intelligence/v1/insight-tasks 与 /analytics。"
    >
      <template #actions>
        <el-button v-perm="'ai:bi:insight:run'" type="primary" @click="openCreate">新建洞察任务</el-button>
        <el-button :loading="loading" @click="loadTasks">刷新</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />
    <GapNotice :items="gapItems" />

    <el-card shadow="never" style="margin-bottom: 12px">
      <template #header>洞察任务</template>
      <el-table v-loading="loading" :data="tasks" border stripe max-height="360">
        <el-table-column prop="id" label="ID" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
        <el-table-column prop="name" label="名称" min-width="130" show-overflow-tooltip />
        <el-table-column prop="target_type" label="目标类型" width="100" />
        <el-table-column prop="target_id" label="目标 ID" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
        <el-table-column prop="trigger_type" label="触发方式" width="100" />
        <el-table-column prop="cron_expr" label="Cron" min-width="110" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="last_run_at" label="最近运行" width="140" :formatter="(row: AiRecord) => formatDateTime(row.last_run_at)" />
        <el-table-column prop="created_at" label="创建时间" width="140" :formatter="(row: AiRecord) => formatDateTime(row.created_at)" />
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'ai:bi:insight:run'" link type="primary" @click="runTask(row)">运行</el-button>
            <el-button link type="primary" @click="openResults(row)">结果</el-button>
            <el-button v-perm="'ai:bi:insight:subscribe'" link type="primary" @click="subscribeTask(row)">订阅</el-button>
            <el-button v-perm="'ai:bi:export'" link type="primary" :loading="exportingCsv" @click="downloadCsv(row)">导出CSV</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无洞察任务" :image-size="60" />
        </template>
      </el-table>
      <el-pagination
        style="margin-top: 12px; justify-content: flex-end"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="size"
        :current-page="page"
        @current-change="changePage"
      />
    </el-card>

    <el-row :gutter="12">
      <el-col :xs="24" :lg="16">
        <el-card shadow="never" style="margin-bottom: 12px">
          <template #header>归因分析</template>
          <el-alert v-if="attrError" type="error" :closable="false" show-icon :title="attrError" style="margin-bottom: 12px" />
          <el-form label-width="90px">
            <el-form-item label="指标 ID" required><el-input v-model="attrForm.metric_id" /></el-form-item>
            <el-form-item label="归因维度" required><el-input v-model="attrForm.dimension_field" placeholder="如 channel" /></el-form-item>
            <el-form-item label="算法">
              <el-select v-model="attrForm.algorithm" style="width: 100%">
                <el-option label="贡献度（CONTRIBUTION）" value="CONTRIBUTION" />
                <el-option label="对比（COMPARE）" value="COMPARE" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button v-perm="'ai:bi:attribution:run'" type="primary" :loading="attrLoading" @click="runAttribution">计算归因</el-button>
              <el-button :loading="historyLoading" @click="loadAttributions">历史归因</el-button>
            </el-form-item>
          </el-form>
          <pre v-if="attrResult" class="fl-mono result-json">{{ JSON.stringify(attrResult, null, 2) }}</pre>
          <el-alert v-if="historyError" type="error" :closable="false" show-icon :title="historyError" style="margin: 12px 0" />
          <el-table v-if="attrRows.length" :data="attrRows" border size="small" max-height="240">
            <el-table-column prop="id" label="ID" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
            <el-table-column prop="metric_id" label="指标" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
            <el-table-column prop="dimension_field" label="维度" width="100" show-overflow-tooltip />
            <el-table-column prop="algorithm" label="算法" width="110" show-overflow-tooltip />
            <el-table-column prop="main_factor" label="主因" min-width="120" show-overflow-tooltip />
            <el-table-column prop="created_at" label="时间" width="140" :formatter="(row: AiRecord) => formatDateTime(row.created_at)" />
          </el-table>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="8">
        <el-card shadow="never">
          <template #header>报表导出</template>
          <el-alert v-if="exportError" type="error" :closable="false" show-icon :title="exportError" style="margin-bottom: 12px" />
          <el-form label-width="90px">
            <el-form-item label="报表类型"><el-input v-model="exportForm.report_type" placeholder="选填，如 INSIGHT" /></el-form-item>
            <el-form-item label="指标 ID"><el-input v-model="exportForm.metric_id" placeholder="选填" /></el-form-item>
            <el-form-item label="格式">
              <el-select v-model="exportForm.format" style="width: 100%">
                <el-option label="XLSX" value="XLSX" />
                <el-option label="CSV" value="CSV" />
                <el-option label="PDF" value="PDF" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button v-perm="'ai:bi:export'" type="primary" :loading="exportLoading" @click="submitExport">提交导出</el-button>
            </el-form-item>
          </el-form>
          <pre v-if="exportResult" class="fl-mono result-json">{{ JSON.stringify(exportResult, null, 2) }}</pre>
          <el-empty v-else description="尚未提交导出" :image-size="60" />
        </el-card>

        <el-card shadow="never" style="margin-top: 12px">
          <template #header>
            <span>洞察订阅</span>
            <el-button link type="primary" style="float: right" :loading="subLoading" @click="loadSubscriptions">刷新</el-button>
          </template>
          <el-alert v-if="subError" type="error" :closable="false" show-icon :title="subError" style="margin-bottom: 12px" />
          <el-table :data="subscriptions" v-loading="subLoading" border size="small" max-height="240">
            <el-table-column prop="task_id" label="任务" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
            <el-table-column prop="channels" label="渠道" width="110" show-overflow-tooltip />
            <el-table-column prop="frequency" label="频率" width="90" />
            <el-table-column label="操作" width="120" fixed="right">
              <template #default="{ row }">
                <el-button v-perm="'ai:bi:insight:subscribe'" link type="primary" @click="openSubscription(row)">修改</el-button>
                <el-button v-perm="'ai:bi:insight:subscribe'" link type="danger" @click="cancelSubscription(row)">取消</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty description="暂无订阅" :image-size="50" />
            </template>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-drawer v-model="resultsVisible" title="洞察结果" size="900px">
      <el-alert v-if="resultsError" type="error" :closable="false" show-icon :title="resultsError" style="margin-bottom: 12px" />
      <div class="fl-muted" style="margin-bottom: 8px">任务：{{ resultsTask?.name ?? resultsTask?.id ?? '-' }}</div>
      <el-table v-loading="resultsLoading" :data="results" border size="small" max-height="520">
        <el-table-column prop="id" label="ID" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
        <el-table-column prop="anomaly_type" label="异常类型" width="90" show-overflow-tooltip />
        <el-table-column prop="magnitude" label="幅度" width="70" />
        <el-table-column prop="conclusion" label="结论" min-width="150" show-overflow-tooltip />
        <el-table-column prop="suggestion" label="建议" min-width="150" show-overflow-tooltip />
        <el-table-column prop="confidence" label="置信度" width="70" />
        <el-table-column prop="created_at" label="时间" width="140" :formatter="(row: AiRecord) => formatDateTime(row.created_at)" />
        <template #empty>
          <el-empty description="暂无结果" :image-size="60" />
        </template>
      </el-table>
    </el-drawer>

    <el-dialog v-model="subVisible" :title="subForm.id ? '修改洞察订阅' : '新增洞察订阅'" width="520px">
      <el-alert v-if="subFormError" type="error" :closable="false" show-icon :title="subFormError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="任务 ID" required>
          <el-input v-model="subForm.task_id" :disabled="!!subForm.id" placeholder="洞察任务主键" />
        </el-form-item>
        <el-form-item label="通知渠道" required>
          <el-input v-model="subForm.channels" placeholder="逗号分隔，如 STATION,EMAIL" />
        </el-form-item>
        <el-form-item label="接收人"><el-input v-model="subForm.receivers" placeholder="选填，用户或角色标识，逗号分隔" /></el-form-item>
        <el-form-item label="频率">
          <el-select v-model="subForm.frequency" style="width: 100%">
            <el-option label="实时（REALTIME）" value="REALTIME" />
            <el-option label="每日（DAILY）" value="DAILY" />
            <el-option label="每周（WEEKLY）" value="WEEKLY" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="subVisible = false">取消</el-button>
        <el-button type="primary" :loading="subSaving" @click="submitSubscription">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createVisible" title="新建洞察任务" width="620px">
      <el-alert v-if="createError" type="error" :closable="false" show-icon :title="createError" style="margin-bottom: 12px" />
      <el-form label-width="120px">
        <el-form-item label="名称" required><el-input v-model="form.name" maxlength="128" /></el-form-item>
        <el-form-item label="目标类型">
          <el-select v-model="form.target_type" style="width: 100%">
            <el-option label="指标（METRIC）" value="METRIC" />
            <el-option label="数据集（DATASET）" value="DATASET" />
          </el-select>
        </el-form-item>
        <el-form-item label="目标 ID" required><el-input v-model="form.target_id" placeholder="对应指标/数据集主键" /></el-form-item>
        <el-form-item label="触发方式">
          <el-select v-model="form.trigger_type" style="width: 100%">
            <el-option label="手动（MANUAL）" value="MANUAL" />
            <el-option label="定时（CRON）" value="CRON" />
          </el-select>
        </el-form-item>
        <el-form-item label="Cron"><el-input v-model="form.cron_expr" placeholder="触发方式为 CRON 时填写" /></el-form-item>
        <el-form-item label="规则 JSON">
          <el-input v-model="form.ruleText" type="textarea" :rows="3" class="fl-mono" placeholder='选填，如 {"threshold":2.4}' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSaving" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.result-json {
  margin: 8px 0 0;
  padding: 12px;
  max-height: 240px;
  overflow: auto;
  background: var(--fl-color-fill-light, #f5f7fa);
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.6;
}
</style>
