<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PageHeader, GapNotice } from '@fenglin/ui-admin'
import { summarizeSchema } from '@fenglin/lowcode-runtime'
import {
  lowcodeApi,
  type LowcodeAppView,
  type LowcodeRecordView,
  type LowcodeSubmitResult,
  type LowcodeVersionView,
} from '@/api'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const auth = useAuthStore()
const canDesign = () => auth.can('tenant:lowcode:app:design')
const canPublish = () => auth.can('tenant:lowcode:app:publish')

const rows = ref<LowcodeAppView[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const query = reactive({ env: '', status: '', page: 1, size: 10 })

const createVisible = ref(false)
const saving = ref(false)
const formError = ref('')
const form = reactive({ code: '', name: '', app_type: 'FORM', env: 'DEV', schemaText: '{\n  "fields": []\n}', dataModelText: '{\n  "fields": [],\n  "publishProcessKey": ""\n}' })

const versionsVisible = ref(false)
const versionsLoading = ref(false)
const versionsError = ref('')
const versions = ref<LowcodeVersionView[]>([])
const versionTarget = ref<LowcodeAppView | null>(null)
const rollbackVersion = ref<number | undefined>(undefined)

const previewVisible = ref(false)
const previewApp = ref<LowcodeAppView | null>(null)
const previewSummary = ref(summarizeSchema(null))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await lowcodeApi.list(query)
    rows.value = result.records
    total.value = result.total
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { code: '', name: '', app_type: 'FORM', env: 'DEV', schemaText: '{\n  "fields": []\n}', dataModelText: '{\n  "fields": [],\n  "publishProcessKey": ""\n}' })
  formError.value = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!form.code || !form.name) {
    formError.value = '应用编码与名称为必填项'
    return
  }
  let schema: unknown
  let dataModel: unknown
  try {
    schema = JSON.parse(form.schemaText)
    dataModel = JSON.parse(form.dataModelText)
  } catch {
    formError.value = 'schema 或 dataModel 不是合法 JSON'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    await lowcodeApi.create({
      code: form.code,
      name: form.name,
      app_type: form.app_type,
      env: form.env,
      schema,
      data_model: dataModel,
    })
    ElMessage.success('低代码应用已创建')
    createVisible.value = false
    await load()
  } catch (err) {
    formError.value = describeError(err)
  } finally {
    saving.value = false
  }
}

async function publish(row: LowcodeAppView) {
  try {
    await ElMessageBox.confirm(`确认发布应用「${row.name}」？重复发布将幂等返回当前版本。`, '发布确认', { type: 'warning' })
    const result = await lowcodeApi.publish(row.id)
    ElMessage.success(`已发布，版本 ${result.version_no}${result.process_instance_id ? `，审批实例 ${result.process_instance_id}` : ''}`)
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

async function openVersions(row: LowcodeAppView) {
  versionTarget.value = row
  versionsVisible.value = true
  versionsLoading.value = true
  versionsError.value = ''
  try {
    versions.value = await lowcodeApi.versions(row.id)
    rollbackVersion.value = row.latest_version || undefined
  } catch (err) {
    versionsError.value = describeError(err)
  } finally {
    versionsLoading.value = false
  }
}

async function doRollback() {
  if (!versionTarget.value || !rollbackVersion.value) return
  try {
    await ElMessageBox.confirm(`回滚到版本 ${rollbackVersion.value}？`, '回滚确认', { type: 'warning' })
    await lowcodeApi.rollback(versionTarget.value.id, rollbackVersion.value)
    ElMessage.success('回滚成功')
    versionsVisible.value = false
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

function openPreview(row: LowcodeAppView) {
  previewApp.value = row
  previewSummary.value = summarizeSchema(row.schema)
  previewVisible.value = true
}

// ---------- 表单拖拽设计器 ----------
type FieldType = 'input' | 'textarea' | 'number' | 'date' | 'switch' | 'select' | 'multiselect'

interface DesignField {
  key: string
  name: string
  label: string
  type: FieldType
  required: boolean
  maxLength?: number
  placeholder?: string
  options?: string[]
}

const FIELD_TYPES: Array<{ type: FieldType; label: string; hint: string }> = [
  { type: 'input', label: '单行文本', hint: 'string' },
  { type: 'textarea', label: '多行文本', hint: 'string' },
  { type: 'number', label: '数字', hint: 'number' },
  { type: 'date', label: '日期', hint: 'date' },
  { type: 'switch', label: '开关', hint: 'boolean' },
  { type: 'select', label: '下拉选择', hint: 'string' },
  { type: 'multiselect', label: '多选', hint: 'array' },
]

const FIELD_TYPE_LABELS = Object.fromEntries(FIELD_TYPES.map((item) => [item.type, item.label])) as Record<FieldType, string>
const NAME_PATTERN = /^[a-z][a-z0-9_]{0,63}$/

const designerVisible = ref(false)
const designerTarget = ref<LowcodeAppView | null>(null)
const designerFields = ref<DesignField[]>([])
const selectedFieldKey = ref('')
const designerBusy = ref(false)
const designerError = ref('')
const designerNotice = ref('')
const designerPublishProcessKey = ref('')
const designerPreviewVisible = ref(false)
const previewValues = reactive<Record<string, any>>({})
const dragFieldIndex = ref<number | null>(null)

const selectedField = computed(() =>
  designerFields.value.find((field) => field.key === selectedFieldKey.value) ?? null,
)

function fieldKey() {
  return `f_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`
}

function nextFieldName() {
  let index = designerFields.value.length + 1
  while (designerFields.value.some((field) => field.name === `field_${index}`)) index += 1
  return `field_${index}`
}

function addField(type: FieldType) {
  const index = designerFields.value.length + 1
  const field: DesignField = {
    key: fieldKey(),
    name: nextFieldName(),
    label: `${FIELD_TYPE_LABELS[type]} ${index}`,
    type,
    required: false,
    maxLength: type === 'input' || type === 'textarea' ? 128 : undefined,
    placeholder: undefined,
    options: type === 'select' || type === 'multiselect' ? ['选项A', '选项B'] : undefined,
  }
  designerFields.value.push(field)
  selectedFieldKey.value = field.key
}

function loadDesignerExample() {
  designerFields.value = [
    { key: fieldKey(), name: 'asset_name', label: '资产名称', type: 'input', required: true, maxLength: 64, placeholder: '例如 ThinkPad X1' },
    { key: fieldKey(), name: 'quantity', label: '数量', type: 'number', required: true },
    { key: fieldKey(), name: 'apply_date', label: '申请日期', type: 'date', required: false },
    { key: fieldKey(), name: 'reason', label: '申请说明', type: 'textarea', required: false, maxLength: 500 },
  ]
  selectedFieldKey.value = designerFields.value[0].key
  designerNotice.value = '已加载示例字段，可继续从左侧拖入字段或调整属性。'
}

function parseDesignerFields(app: LowcodeAppView): DesignField[] {
  const schema = app.schema as Record<string, any> | undefined
  const model = app.data_model as Record<string, any> | undefined
  const schemaFields = Array.isArray(schema?.fields)
    ? schema?.fields
    : Array.isArray(schema?.forms?.[0]?.fields) ? schema?.forms?.[0]?.fields : []
  const modelFields: any[] = Array.isArray(model?.fields) ? model.fields : []
  const modelByName = new Map(modelFields.map((item) => [item.name, item]))
  return schemaFields.map((item: any, index: number) => {
    const name = typeof item === 'string' ? item : item?.name ?? `field_${index + 1}`
    const modelField: any = modelByName.get(name) ?? {}
    const rawType = typeof item === 'object' && item?.type ? item.type : modelField.type
    return {
      key: fieldKey(),
      name,
      label: typeof item === 'object' && item?.label ? item.label : name,
      type: toFieldType(rawType),
      required: Boolean((typeof item === 'object' && item?.required) || modelField.required),
      maxLength: typeof item === 'object' && item?.max_length ? item.max_length : modelField.max_length,
      placeholder: typeof item === 'object' ? item?.placeholder : undefined,
      options: typeof item === 'object' && Array.isArray(item?.options) ? item.options : undefined,
    }
  })
}

function toFieldType(type: unknown): FieldType {
  switch (type) {
    case 'number': return 'number'
    case 'date': return 'date'
    case 'boolean': return 'switch'
    case 'array': return 'multiselect'
    case 'textarea': return 'textarea'
    case 'select': return 'select'
    case 'multiselect': return 'multiselect'
    default: return 'input'
  }
}

function toModelType(type: FieldType): string {
  switch (type) {
    case 'number': return 'number'
    case 'switch': return 'boolean'
    case 'date': return 'date'
    case 'multiselect': return 'array'
    default: return 'string'
  }
}

function openDesigner(row: LowcodeAppView) {
  designerTarget.value = row
  designerError.value = ''
  designerNotice.value = ''
  designerPublishProcessKey.value = String((row.data_model as Record<string, any> | undefined)?.publish_process_key ?? '')
  const parsed = parseDesignerFields(row)
  designerFields.value = parsed
  selectedFieldKey.value = parsed[0]?.key ?? ''
  if (!parsed.length) loadDesignerExample()
  designerVisible.value = true
}

function onPaletteDragStart(type: FieldType, event: DragEvent) {
  event.dataTransfer?.setData('text/plain', `palette:${type}`)
}

function onFieldDragStart(index: number, event: DragEvent) {
  dragFieldIndex.value = index
  event.dataTransfer?.setData('text/plain', `field:${index}`)
}

function onCanvasDrop(event: DragEvent) {
  const payload = event.dataTransfer?.getData('text/plain') ?? ''
  if (payload.startsWith('palette:')) {
    addField(payload.substring(8) as FieldType)
  }
}

function onFieldDrop(index: number) {
  if (dragFieldIndex.value === null || dragFieldIndex.value === index) return
  const moved = designerFields.value.splice(dragFieldIndex.value, 1)[0]
  designerFields.value.splice(index, 0, moved)
  dragFieldIndex.value = null
}

function removeField(field: DesignField) {
  designerFields.value = designerFields.value.filter((item) => item.key !== field.key)
  if (selectedFieldKey.value === field.key) selectedFieldKey.value = designerFields.value[0]?.key ?? ''
}

function optionsText(field: DesignField) {
  return (field.options ?? []).join(', ')
}

function updateOptions(field: DesignField, value: string) {
  field.options = value.split(',').map((item) => item.trim()).filter(Boolean)
}

function updateSelectedOptions(value: string) {
  if (selectedField.value) updateOptions(selectedField.value, value)
}

function validateDesign(): string | null {
  if (!designerFields.value.length) return '请至少添加一个字段'
  const names = new Set<string>()
  for (const field of designerFields.value) {
    if (!field.label.trim()) return '字段标签不能为空'
    if (!NAME_PATTERN.test(field.name)) return `字段名「${field.name}」需小写字母开头，仅含小写字母/数字/下划线`
    if (names.has(field.name)) return `字段名重复：${field.name}`
    names.add(field.name)
    if ((field.type === 'select' || field.type === 'multiselect') && !(field.options?.length)) {
      return `字段「${field.label}」需要至少一个选项`
    }
  }
  return null
}

function buildSchema() {
  const fields = designerFields.value.map((field) => ({
    name: field.name,
    label: field.label,
    type: field.type,
    required: field.required,
    max_length: field.maxLength || undefined,
    placeholder: field.placeholder || undefined,
    options: field.options?.length ? field.options : undefined,
  }))
  return {
    version: 1,
    fields,
    forms: [{ key: 'main', name: '主表单', fields }],
    pages: [{ key: 'home', name: '表单页' }],
  }
}

function buildDataModel() {
  return {
    publish_process_key: designerPublishProcessKey.value.trim() || undefined,
    fields: designerFields.value.map((field) => ({
      name: field.name,
      type: toModelType(field.type),
      required: field.required,
      max_length: field.maxLength || undefined,
    })),
  }
}

async function saveDesign() {
  const local = validateDesign()
  if (local) {
    designerError.value = local
    return
  }
  if (!designerTarget.value) return
  designerBusy.value = true
  designerError.value = ''
  designerNotice.value = ''
  try {
    const updated = await lowcodeApi.update(designerTarget.value.id, {
      name: designerTarget.value.name,
      app_type: designerTarget.value.app_type,
      env: designerTarget.value.env,
      schema: buildSchema(),
      data_model: buildDataModel(),
    })
    designerTarget.value = updated
    designerNotice.value = `schema 已保存（${designerFields.value.length} 个字段），状态 ${updated.status}。`
    ElMessage.success('表单 schema 已保存')
    await load()
  } catch (err) {
    designerError.value = describeError(err)
  } finally {
    designerBusy.value = false
  }
}

async function saveAndPublish() {
  const local = validateDesign()
  if (local) {
    designerError.value = local
    return
  }
  if (!designerTarget.value) return
  designerBusy.value = true
  designerError.value = ''
  try {
    const updated = await lowcodeApi.update(designerTarget.value.id, {
      name: designerTarget.value.name,
      app_type: designerTarget.value.app_type,
      env: designerTarget.value.env,
      schema: buildSchema(),
      data_model: buildDataModel(),
    })
    designerTarget.value = updated
    const result = await lowcodeApi.publish(updated.id)
    designerNotice.value = `已发布版本 v${result.version_no}，状态 ${result.status}${result.process_instance_id ? `，审批实例 ${result.process_instance_id}` : ''}`
    ElMessage.success(`已发布 v${result.version_no}`)
    await load()
  } catch (err) {
    designerError.value = describeError(err)
  } finally {
    designerBusy.value = false
  }
}

function openDesignerPreview() {
  for (const key of Object.keys(previewValues)) delete previewValues[key]
  for (const field of designerFields.value) {
    previewValues[field.name] = field.type === 'switch' ? false : field.type === 'multiselect' ? [] : undefined
  }
  designerPreviewVisible.value = true
}

// ---------- 运行时数据提交 ----------
const submitVisible = ref(false)
const submitTarget = ref<LowcodeAppView | null>(null)
const submitFields = ref<DesignField[]>([])
const submitValues = reactive<Record<string, any>>({})
const submitBusy = ref(false)
const submitError = ref('')
const submitResult = ref<LowcodeSubmitResult | null>(null)
const records = ref<LowcodeRecordView[]>([])
const recordsLoading = ref(false)

function openSubmit(row: LowcodeAppView) {
  submitTarget.value = row
  submitFields.value = parseDesignerFields(row)
  for (const key of Object.keys(submitValues)) delete submitValues[key]
  for (const field of submitFields.value) {
    submitValues[field.name] = field.type === 'switch' ? false : field.type === 'multiselect' ? [] : undefined
  }
  submitError.value = ''
  submitResult.value = null
  submitVisible.value = true
  void loadRecords(row)
}

async function loadRecords(row: LowcodeAppView) {
  recordsLoading.value = true
  try {
    const result = await lowcodeApi.records(row.code, { page: 1, size: 20 })
    records.value = result.records
  } catch (err) {
    submitError.value = describeError(err)
  } finally {
    recordsLoading.value = false
  }
}

async function submitData() {
  if (!submitTarget.value) return
  submitBusy.value = true
  submitError.value = ''
  submitResult.value = null
  try {
    const payload: Record<string, unknown> = {}
    for (const field of submitFields.value) {
      const value = submitValues[field.name]
      if (value === undefined || value === null || value === '') continue
      payload[field.name] = value
    }
    submitResult.value = await lowcodeApi.submitData(submitTarget.value.code, payload)
    ElMessage.success(`数据已落库：${submitResult.value.record_no}`)
    await loadRecords(submitTarget.value)
  } catch (err) {
    submitError.value = describeError(err)
  } finally {
    submitBusy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader module="低代码中台 · A-25" title="低代码" description="应用创建、拖拽表单设计、schema 保存与发布、数据提交落库。">
      <template #actions>
        <el-button v-perm="'tenant:lowcode:app:design'" type="primary" @click="openCreate">新建应用</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <GapNotice
      :items="[
        'A-25 低代码设计器：拖拽字段生成 schema 与 data_model，保存到 hub_lowcode_app 并重建 hub_lowcode_form/model 索引。',
        '发布生成 hub_lowcode_version 版本快照；data_model.publish_process_key 可关联工作流审批（留空则直接发布）。',
        '数据提交走 HUB-API-1204，按 data_model.fields 做必填/类型/长度校验后写入 hub_lowcode_record。',
        '当前权限：设计=' + (canDesign() ? '具备' : '缺失') + '，发布/回滚=' + (canPublish() ? '具备' : '缺失') + '。',
      ]"
    />

    <div class="fl-card">
      <div class="fl-toolbar">
        <el-select v-model="query.env" placeholder="全部环境" clearable style="width: 140px">
          <el-option label="DEV" value="DEV" />
          <el-option label="TEST" value="TEST" />
          <el-option label="PROD" value="PROD" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px">
          <el-option label="DRAFT" value="DRAFT" />
          <el-option label="PUBLISHED" value="PUBLISHED" />
          <el-option label="OFFLINE" value="OFFLINE" />
        </el-select>
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      </div>
      <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />
      <el-table :data="rows" v-loading="loading" border stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="code" label="编码" width="160" />
        <el-table-column prop="name" label="名称" min-width="150" />
        <el-table-column prop="app_type" label="类型" width="100" />
        <el-table-column prop="env" label="环境" width="90" />
        <el-table-column prop="status" label="状态" width="110" />
        <el-table-column prop="latest_version" label="最新版本" width="100" />
        <el-table-column label="发布时间" width="180">
          <template #default="{ row }">{{ row.published_at ? new Date(row.published_at).toLocaleString() : '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="320" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'tenant:lowcode:app:design'" link type="primary" @click="openDesigner(row)">设计</el-button>
            <el-button link type="primary" @click="openPreview(row)">预览</el-button>
            <el-button v-perm="'tenant:lowcode:app:publish'" link type="success" @click="publish(row)">发布</el-button>
            <el-button link @click="openVersions(row)">版本</el-button>
            <el-button link type="warning" @click="openSubmit(row)">数据</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        style="margin-top: 16px; justify-content: flex-end"
        @change="load"
      />
    </div>

    <el-dialog v-model="createVisible" title="新建低代码应用" width="760px">
      <el-alert v-if="formError" type="error" :closable="false" show-icon :title="formError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="应用编码" required><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="应用名称" required><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="应用类型">
          <el-select v-model="form.app_type" style="width: 100%">
            <el-option label="FORM" value="FORM" />
            <el-option label="PAGE" value="PAGE" />
            <el-option label="COMBO" value="COMBO" />
          </el-select>
        </el-form-item>
        <el-form-item label="环境">
          <el-select v-model="form.env" style="width: 100%">
            <el-option label="DEV" value="DEV" />
            <el-option label="TEST" value="TEST" />
          </el-select>
        </el-form-item>
        <el-form-item label="schema JSON"><el-input v-model="form.schemaText" type="textarea" :rows="8" class="fl-mono" /></el-form-item>
        <el-form-item label="数据模型"><el-input v-model="form.dataModelText" type="textarea" :rows="6" class="fl-mono" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="versionsVisible" title="版本与回滚" width="720px">
      <div v-if="versionTarget" class="fl-muted" style="margin-bottom: 12px">
        应用：{{ versionTarget.name }}（{{ versionTarget.code }}）
      </div>
      <el-alert v-if="versionsError" type="error" :closable="false" show-icon :title="versionsError" style="margin-bottom: 12px" />
      <div class="fl-toolbar">
        <el-input-number v-model="rollbackVersion" :min="1" placeholder="版本号" />
        <el-button v-perm="'tenant:lowcode:app:publish'" type="warning" @click="doRollback">回滚到该版本</el-button>
      </div>
      <el-table :data="versions" v-loading="versionsLoading" border size="small" max-height="360">
        <el-table-column prop="version_no" label="版本" width="80" />
        <el-table-column prop="status" label="状态" width="110" />
        <el-table-column prop="process_instance_id" label="审批实例" min-width="160" />
        <el-table-column label="发布时间" width="180">
          <template #default="{ row }">{{ row.published_at ? new Date(row.published_at).toLocaleString() : '-' }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-drawer v-model="previewVisible" title="schema 预览" size="520px">
      <div v-if="previewApp">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="应用">{{ previewApp.name }}（{{ previewApp.code }}）</el-descriptions-item>
          <el-descriptions-item label="字段数">{{ previewSummary.fieldCount }}</el-descriptions-item>
          <el-descriptions-item label="最新版本">{{ previewApp.latest_version }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-for="warning in previewSummary.warnings"
          :key="warning"
          type="warning"
          :closable="false"
          show-icon
          :title="warning"
          style="margin-top: 12px"
        />
        <el-table v-if="previewSummary.fields.length" :data="previewSummary.fields" border size="small" style="margin-top: 12px">
          <el-table-column prop="name" label="字段" />
          <el-table-column prop="label" label="标签" />
          <el-table-column prop="type" label="类型" width="100" />
          <el-table-column prop="required" label="必填" width="80" />
        </el-table>
        <h4>原始 schema</h4>
        <pre class="fl-pre">{{ JSON.stringify(previewApp.schema ?? {}, null, 2) }}</pre>
      </div>
    </el-drawer>

    <!-- B7：拖拽表单设计器 -->
    <el-dialog v-model="designerVisible" title="表单拖拽设计器" width="92%" top="4vh">
      <template v-if="designerTarget">
        <div class="fl-toolbar" style="margin-bottom: 12px">
          <el-tag>应用：{{ designerTarget.name }}（{{ designerTarget.code }}）</el-tag>
          <el-tag :type="designerTarget.status === 'DRAFT' ? 'warning' : 'success'">{{ designerTarget.status }}</el-tag>
          <el-input v-model="designerPublishProcessKey" placeholder="发布审批流程键（可选）" style="width: 240px" />
          <el-button @click="loadDesignerExample">示例字段</el-button>
          <el-button @click="openDesignerPreview">预览</el-button>
          <el-button :loading="designerBusy" @click="saveDesign">保存 schema</el-button>
          <el-button v-perm="'tenant:lowcode:app:publish'" :loading="designerBusy" type="success" @click="saveAndPublish">保存并发布</el-button>
        </div>
        <el-alert v-if="designerError" type="error" :closable="false" show-icon :title="designerError" style="margin-bottom: 12px" />
        <el-alert v-else-if="designerNotice" type="success" :closable="false" show-icon :title="designerNotice" style="margin-bottom: 12px" />

        <div class="lc-designer">
          <div class="lc-palette">
            <div class="lc-panel-title">字段面板</div>
            <div
              v-for="item in FIELD_TYPES"
              :key="item.type"
              class="lc-palette-item"
              draggable="true"
              @dragstart="onPaletteDragStart(item.type, $event)"
              @click="addField(item.type)"
            >
              <span>{{ item.label }}</span>
              <span class="lc-muted">{{ item.hint }}</span>
            </div>
            <div class="lc-tip">拖拽或点击字段加入表单；拖动画布内字段可排序。</div>
          </div>

          <div class="lc-canvas" @dragover.prevent @drop="onCanvasDrop">
            <div class="lc-panel-title">表单画布（{{ designerFields.length }} 个字段）</div>
            <div v-if="!designerFields.length" class="lc-empty">从左侧拖入字段，或点击“示例字段”快速开始</div>
            <div
              v-for="(field, index) in designerFields"
              :key="field.key"
              class="lc-field"
              :class="{ 'lc-field--active': selectedFieldKey === field.key }"
              draggable="true"
              @dragstart="onFieldDragStart(index, $event)"
              @dragover.prevent
              @drop="onFieldDrop(index)"
              @click="selectedFieldKey = field.key"
            >
              <div class="lc-field-head">
                <span class="lc-field-label">{{ field.label }}</span>
                <span class="lc-muted">{{ FIELD_TYPE_LABELS[field.type] }}</span>
                <el-tag v-if="field.required" type="danger" size="small">必填</el-tag>
                <el-button link type="danger" size="small" @click.stop="removeField(field)">删除</el-button>
              </div>
              <div class="lc-field-preview">
                <el-input v-if="field.type === 'input'" disabled :placeholder="field.placeholder || field.label" />
                <el-input v-else-if="field.type === 'textarea'" type="textarea" :rows="2" disabled :placeholder="field.placeholder || field.label" />
                <el-input-number v-else-if="field.type === 'number'" disabled :model-value="0" />
                <el-date-picker v-else-if="field.type === 'date'" disabled type="date" style="width: 100%" />
                <el-switch v-else-if="field.type === 'switch'" disabled />
                <el-select v-else disabled :multiple="field.type === 'multiselect'" style="width: 100%" placeholder="请选择" />
              </div>
            </div>
          </div>

          <div class="lc-props">
            <div class="lc-panel-title">属性面板</div>
            <template v-if="selectedField">
              <el-form label-position="top" size="small">
                <el-form-item label="标签">
                  <el-input v-model="selectedField.label" />
                </el-form-item>
                <el-form-item label="字段名（数据列）">
                  <el-input v-model="selectedField.name" placeholder="小写字母开头" />
                </el-form-item>
                <el-form-item label="控件类型">
                  <el-select v-model="selectedField.type" style="width: 100%">
                    <el-option v-for="item in FIELD_TYPES" :key="item.type" :label="item.label" :value="item.type" />
                  </el-select>
                </el-form-item>
                <el-form-item label="占位提示">
                  <el-input v-model="selectedField.placeholder" />
                </el-form-item>
                <el-form-item label="必填">
                  <el-switch v-model="selectedField.required" />
                </el-form-item>
                <el-form-item v-if="selectedField.type === 'input' || selectedField.type === 'textarea'" label="最大长度">
                  <el-input-number v-model="selectedField.maxLength" :min="1" :max="2000" style="width: 100%" />
                </el-form-item>
                <el-form-item v-if="selectedField.type === 'select' || selectedField.type === 'multiselect'" label="选项（逗号分隔）">
                  <el-input
                    :model-value="optionsText(selectedField)"
                    @update:model-value="updateSelectedOptions"
                  />
                </el-form-item>
              </el-form>
            </template>
            <el-empty v-else description="选择字段查看属性" :image-size="60" />
          </div>
        </div>
      </template>
    </el-dialog>

    <el-dialog v-model="designerPreviewVisible" title="表单预览" width="620px">
      <el-form label-width="110px">
        <el-form-item v-for="field in designerFields" :key="field.key" :label="field.label" :required="field.required">
          <el-input v-if="field.type === 'input'" v-model="previewValues[field.name]" :maxlength="field.maxLength" :placeholder="field.placeholder || field.label" />
          <el-input v-else-if="field.type === 'textarea'" v-model="previewValues[field.name]" type="textarea" :rows="3" :maxlength="field.maxLength" />
          <el-input-number v-else-if="field.type === 'number'" v-model="previewValues[field.name]" />
          <el-date-picker v-else-if="field.type === 'date'" v-model="previewValues[field.name]" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          <el-switch v-else-if="field.type === 'switch'" v-model="previewValues[field.name]" />
          <el-select v-else v-model="previewValues[field.name]" :multiple="field.type === 'multiselect'" style="width: 100%">
            <el-option v-for="option in field.options || []" :key="option" :label="option" :value="option" />
          </el-select>
        </el-form-item>
      </el-form>
    </el-dialog>

    <!-- B7：运行时数据提交 -->
    <el-dialog v-model="submitVisible" title="表单数据提交（真实落库）" width="820px">
      <template v-if="submitTarget">
        <div class="fl-muted" style="margin-bottom: 12px">应用：{{ submitTarget.name }}（{{ submitTarget.code }}） / 状态：{{ submitTarget.status }}</div>
      </template>
      <el-alert v-if="submitError" type="error" :closable="false" show-icon :title="submitError" style="margin-bottom: 12px" />
      <el-alert v-if="submitResult" type="success" :closable="false" show-icon :title="`记录已落库：${submitResult.record_no}（${submitResult.status}）`" style="margin-bottom: 12px" />
      <el-form label-width="110px">
        <el-form-item v-for="field in submitFields" :key="field.key" :label="field.label" :required="field.required">
          <el-input v-if="field.type === 'input'" v-model="submitValues[field.name]" :maxlength="field.maxLength" :placeholder="field.placeholder || field.label" />
          <el-input v-else-if="field.type === 'textarea'" v-model="submitValues[field.name]" type="textarea" :rows="3" :maxlength="field.maxLength" />
          <el-input-number v-else-if="field.type === 'number'" v-model="submitValues[field.name]" />
          <el-date-picker v-else-if="field.type === 'date'" v-model="submitValues[field.name]" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
          <el-switch v-else-if="field.type === 'switch'" v-model="submitValues[field.name]" />
          <el-select v-else v-model="submitValues[field.name]" :multiple="field.type === 'multiselect'" style="width: 100%">
            <el-option v-for="option in field.options || []" :key="option" :label="option" :value="option" />
          </el-select>
        </el-form-item>
      </el-form>
      <div class="fl-toolbar" style="margin-bottom: 12px">
        <el-button type="primary" :loading="submitBusy" @click="submitData">提交数据</el-button>
        <el-button :loading="recordsLoading" @click="submitTarget && loadRecords(submitTarget)">刷新记录</el-button>
      </div>
      <h4 style="margin: 8px 0; font-size: 13px">已落库记录</h4>
      <el-table :data="records" v-loading="recordsLoading" border size="small" max-height="260">
        <el-table-column prop="record_no" label="记录号" width="180" />
        <el-table-column prop="status" label="状态" width="110" />
        <el-table-column label="数据" min-width="300">
          <template #default="{ row }">{{ JSON.stringify(row.data) }}</template>
        </el-table-column>
        <el-table-column label="提交时间" width="180">
          <template #default="{ row }">{{ row.created_at ? new Date(row.created_at).toLocaleString() : '-' }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<style scoped>
h4 {
  margin: 16px 0 8px;
  font-size: 13px;
}
.lc-designer {
  display: grid;
  grid-template-columns: 180px minmax(0, 1fr) 280px;
  gap: 12px;
}
.lc-palette,
.lc-props {
  border: 1px solid var(--fl-color-border, #e5e7eb);
  border-radius: 8px;
  padding: 10px;
  background: #f8fafc;
}
.lc-panel-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.lc-palette-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 10px;
  margin-bottom: 8px;
  border: 1px solid #dbe3ee;
  border-radius: 6px;
  background: #fff;
  cursor: grab;
  font-size: 13px;
}
.lc-palette-item:hover {
  border-color: #2563eb;
}
.lc-muted {
  color: var(--fl-color-text-secondary);
  font-size: 12px;
}
.lc-tip {
  color: var(--fl-color-text-secondary);
  font-size: 12px;
  line-height: 1.5;
  margin-top: 8px;
}
.lc-canvas {
  min-height: 440px;
  padding: 10px;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  background: #fff;
}
.lc-empty {
  color: #94a3b8;
  font-size: 13px;
  text-align: center;
  padding: 80px 0;
}
.lc-field {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px;
  margin-bottom: 10px;
  background: #fbfdff;
  cursor: grab;
}
.lc-field--active {
  border-color: #2563eb;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.15);
}
.lc-field-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.lc-field-label {
  font-weight: 600;
  font-size: 13px;
}
.lc-field-preview {
  pointer-events: none;
}
</style>
