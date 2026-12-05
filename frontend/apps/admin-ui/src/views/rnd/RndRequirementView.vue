<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { GapNotice, PageHeader, ID_COLUMN_WIDTH } from '@fenglin/ui-admin'
import {
  rndApi,
  type RndId,
  type RndProduct,
  type RndRelation,
  type RndRequirement,
  type RndStatus,
} from '@fenglin/api-client'
import { describeError } from '@/utils/error'

const products = ref<RndProduct[]>([])
const requirements = ref<RndRequirement[]>([])
const statuses = ref<RndStatus[]>([])
const selectedProductId = ref<RndId | ''>('')
const statusFilter = ref('')
const assigneeFilter = ref('')
const keywordFilter = ref('')
const loading = ref(false)
const error = ref('')

const statusVisible = ref(false)
const statusSaving = ref(false)
const statusError = ref('')
const statusEditingId = ref<RndId | ''>('')
const statusForm = reactive({ status_code: '', status_name: '', category: 'todo', color: '#409EFF', sort_no: 1 })


const relationVisible = ref(false)
const relationLoading = ref(false)
const relationTarget = ref<RndRequirement | null>(null)
const relations = ref<RndRelation[]>([])
const relationForm = reactive({ dst_requirement_id: '', relation_type: 'relate' })

const createVisible = ref(false)
const createSaving = ref(false)
const createError = ref('')
const form = reactive({
  title: '',
  req_type: 'STORY',
  priority: 'P2',
  assignee_id: '',
  estimate_hours: '',
  acceptance_criteria: '',
  plan_start_at: '',
  plan_end_at: '',
})

const transitions: Record<string, string[]> = {
  TODO: ['REVIEWING', 'DOING'],
  REVIEWING: ['REVIEWED', 'REJECTED'],
  REJECTED: ['REVIEWING'],
  REVIEWED: ['DOING', 'CLOSED'],
  DOING: ['DONE', 'CLOSED'],
  DONE: ['CLOSED'],
}

const defaultStatusLabels: Record<string, string> = {
  TODO: '待处理',
  REVIEWING: '评审中',
  REVIEWED: '已评审',
  REJECTED: '已驳回',
  DOING: '进行中',
  DONE: '已完成',
  CLOSED: '已关闭',
}

const statusLabels = computed<Record<string, string>>(() => {
  const labels = { ...defaultStatusLabels }
  for (const item of statuses.value) {
    labels[item.status_code] = item.status_name
  }
  return labels
})

const categoryLabels: Record<string, string> = {
  todo: '未开始',
  doing: '进行中',
  done: '已完成',
}

const gapItems = [
  '需求评审会调用工作流服务（rndRequirementReview），工作流服务不可用时提交评审返回真实错误。',
  '关联关系以「关联 / 被关联」列表展示，不做图形化拓扑。',
]

const filteredRequirements = computed(() =>
  statusFilter.value ? requirements.value.filter((item) => item.status_code === statusFilter.value) : requirements.value,
)

function statusLabel(value?: string) {
  return value ? statusLabels.value[value] ?? value : '-'
}

function statusType(value?: string) {
  if (value === 'DONE' || value === 'CLOSED' || value === 'REVIEWED') return 'success'
  if (value === 'REJECTED') return 'danger'
  if (value === 'DOING' || value === 'REVIEWING') return 'warning'
  return 'info'
}

async function loadProducts() {
  try {
    products.value = await rndApi.products.list({ page: 1, size: 100 })
    if (!selectedProductId.value && products.value.length) {
      selectedProductId.value = products.value[0].id
    }
    await loadStatuses()
    await loadRequirements()
  } catch (err) {
    error.value = describeError(err)
  }
}

async function loadStatuses() {
  if (!selectedProductId.value) {
    statuses.value = []
    return
  }
  try {
    statuses.value = await rndApi.products.statuses(selectedProductId.value)
  } catch {
    statuses.value = []
  }
}

async function onProductChange() {
  statusFilter.value = ''
  await loadStatuses()
  await loadRequirements()
}

async function loadRequirements() {
  if (!selectedProductId.value) {
    requirements.value = []
    return
  }
  loading.value = true
  error.value = ''
  try {
    requirements.value = await rndApi.requirements.list({
      productId: selectedProductId.value,
      statusCode: statusFilter.value || undefined,
      assigneeId: assigneeFilter.value.trim() || undefined,
      keyword: keywordFilter.value.trim() || undefined,
      page: 1,
      size: 200,
    })
  } catch (err) {
    requirements.value = []
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

async function submitCreate() {
  if (!selectedProductId.value || !form.title.trim()) {
    createError.value = '请选择产品并填写标题'
    return
  }
  createSaving.value = true
  createError.value = ''
  try {
    await rndApi.requirements.create({
      product_id: selectedProductId.value,
      title: form.title.trim(),
      req_type: form.req_type,
      priority: form.priority,
      assignee_id: form.assignee_id ? form.assignee_id : undefined,
      estimate_hours: form.estimate_hours || undefined,
      acceptance_criteria: form.acceptance_criteria.trim() || undefined,
      plan_start_at: form.plan_start_at || undefined,
      plan_end_at: form.plan_end_at || undefined,
    })
    ElMessage.success('需求已创建')
    createVisible.value = false
    Object.assign(form, { title: '', assignee_id: '', estimate_hours: '', acceptance_criteria: '', plan_start_at: '', plan_end_at: '' })
    await loadRequirements()
  } catch (err) {
    createError.value = describeError(err)
  } finally {
    createSaving.value = false
  }
}

async function transition(row: RndRequirement, target: string) {
  try {
    await rndApi.requirements.transition(row.id, target)
    ElMessage.success(`需求已流转至 ${statusLabel(target)}`)
    await loadRequirements()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function submitReview(row: RndRequirement) {
  try {
    const result = await rndApi.requirements.review(row.id)
    ElMessage.success(`已提交评审（实例 ${result.approval_instance_id ?? '待工作流返回'}）`)
    await loadRequirements()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function openRelations(row: RndRequirement) {
  relationTarget.value = row
  relationVisible.value = true
  relationForm.dst_requirement_id = ''
  await loadRelations()
}

async function loadRelations() {
  if (!relationTarget.value) return
  relationLoading.value = true
  try {
    relations.value = await rndApi.requirements.relations(relationTarget.value.id)
  } catch (err) {
    relations.value = []
    ElMessage.error(describeError(err))
  } finally {
    relationLoading.value = false
  }
}

async function submitRelation() {
  if (!relationTarget.value || !relationForm.dst_requirement_id) {
    ElMessage.warning('请选择被关联需求')
    return
  }
  try {
    await rndApi.requirements.addRelation(relationTarget.value.id, {
      dst_requirement_id: relationForm.dst_requirement_id,
      relation_type: relationForm.relation_type,
    })
    ElMessage.success('关联已建立')
    relationForm.dst_requirement_id = ''
    await loadRelations()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function openStatusDialog() {
  statusVisible.value = true
  resetStatusForm()
  void loadStatuses()
}

function resetStatusForm() {
  statusEditingId.value = ''
  Object.assign(statusForm, {
    status_code: '',
    status_name: '',
    category: 'todo',
    color: '#409EFF',
    sort_no: statuses.value.length + 1,
  })
  statusError.value = ''
}

function editStatus(row: RndStatus) {
  statusEditingId.value = row.id
  Object.assign(statusForm, {
    status_code: row.status_code,
    status_name: row.status_name,
    category: row.category || 'todo',
    color: row.color || '#409EFF',
    sort_no: row.sort_no ?? statuses.value.length + 1,
  })
  statusError.value = ''
}

async function submitStatus() {
  if (!selectedProductId.value) return
  if (!statusForm.status_name.trim() || (!statusEditingId.value && !statusForm.status_code.trim())) {
    statusError.value = '请填写状态名称与编码'
    return
  }
  statusSaving.value = true
  statusError.value = ''
  try {
    if (statusEditingId.value) {
      await rndApi.products.updateStatus(selectedProductId.value, statusEditingId.value, {
        status_name: statusForm.status_name.trim(),
        category: statusForm.category,
        color: statusForm.color || undefined,
        sort_no: statusForm.sort_no,
      })
      ElMessage.success('状态已更新')
    } else {
      await rndApi.products.createStatus(selectedProductId.value, {
        status_code: statusForm.status_code.trim().toUpperCase(),
        status_name: statusForm.status_name.trim(),
        category: statusForm.category,
        color: statusForm.color || undefined,
        sort_no: statusForm.sort_no,
      })
      ElMessage.success('状态已新增')
    }
    await loadStatuses()
    await loadRequirements()
    resetStatusForm()
  } catch (err) {
    statusError.value = describeError(err)
  } finally {
    statusSaving.value = false
  }
}

async function removeStatus(row: RndStatus) {
  if (!selectedProductId.value) return
  try {
    await ElMessageBox.confirm(`确认删除状态「${row.status_name}」？已被需求引用或为默认入口的状态不允许删除。`, '删除状态', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await rndApi.products.deleteStatus(selectedProductId.value, row.id)
    ElMessage.success('状态已删除')
    await loadStatuses()
    await loadRequirements()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

onMounted(loadProducts)
</script>

<template>
  <div>
    <PageHeader
      module="云研 R&D"
      title="需求管理"
      description="需求创建、状态流转与评审；数据来自 /api/rnd/v1/requirements。"
    >
      <template #actions>
        <el-select v-model="selectedProductId" placeholder="选择产品" style="width: 220px" @change="onProductChange">
          <el-option v-for="product in products" :key="product.id" :label="`${product.product_code} ${product.name}`" :value="product.id" />
        </el-select>
        <el-button v-perm="'tenant:devops:status:manage'" @click="openStatusDialog">状态方案</el-button>
        <el-input v-model="keywordFilter" placeholder="标题/编号关键字" clearable style="width: 170px" @change="loadRequirements" />
        <el-input v-model="assigneeFilter" placeholder="负责人ID" clearable style="width: 140px" @change="loadRequirements" />
        <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 140px" @change="loadRequirements">
          <el-option v-for="(label, code) in statusLabels" :key="code" :label="label" :value="code" />
        </el-select>
        <el-button v-perm="'biz:devops:requirement:create'" type="primary" @click="createVisible = true">新建需求</el-button>
        <el-button :loading="loading" @click="loadRequirements">刷新</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />
    <GapNotice :items="gapItems" />

    <el-card shadow="never">
      <el-table :data="filteredRequirements" v-loading="loading" border stripe max-height="560">
        <el-table-column prop="req_no" label="需求编号" width="140" />
        <el-table-column prop="title" label="标题" min-width="220" />
        <el-table-column prop="req_type" label="类型" width="100" />
        <el-table-column prop="priority" label="优先级" width="90" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status_code)">{{ row.status_name ?? statusLabel(row.status_code) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="assignee_id" label="负责人" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
        <el-table-column prop="estimate_hours" label="预估工时" width="110" />
        <el-table-column prop="plan_end_at" label="计划完成" width="130" />
        <el-table-column label="操作" width="300">
          <template #default="{ row }">
            <el-button
              v-if="row.status_code === 'TODO'"
              v-perm="'biz:devops:requirement:review'"
              link
              type="primary"
              @click="submitReview(row)"
            >提交评审</el-button>
            <el-button v-perm="'biz:devops:requirement:view'" link type="primary" @click="openRelations(row)">关联</el-button>
            <el-dropdown v-if="transitions[row.status_code]" trigger="click" @command="(target: string) => transition(row, target)">
              <el-button v-perm="'biz:devops:requirement:transition'" link type="primary">流转</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="target in transitions[row.status_code]" :key="target" :command="target">
                    {{ statusLabel(target) }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="relationVisible" :title="`需求关联 · ${relationTarget?.req_no ?? ''}`" width="720px">
      <div class="fl-toolbar">
        <el-select v-model="relationForm.dst_requirement_id" filterable placeholder="选择被关联需求" style="width: 300px">
          <el-option
            v-for="item in requirements.filter((r) => r.id !== relationTarget?.id)"
            :key="item.id"
            :label="`${item.req_no ?? item.id} ${item.title}`"
            :value="item.id"
          />
        </el-select>
        <el-select v-model="relationForm.relation_type" style="width: 140px">
          <el-option label="关联" value="relate" />
          <el-option label="依赖" value="depends" />
          <el-option label="阻塞" value="blocks" />
        </el-select>
        <el-button v-perm="'biz:devops:requirement:update'" type="primary" @click="submitRelation">建立关联</el-button>
      </div>
      <el-table :data="relations" v-loading="relationLoading" border stripe size="small" max-height="320">
        <el-table-column label="方向" width="90">
          <template #default="{ row }">{{ row.direction === 'out' ? '关联' : '被关联' }}</template>
        </el-table-column>
        <el-table-column label="需求" min-width="260">
          <template #default="{ row }">
            {{ row.direction === 'out' ? `${row.dst_req_no ?? row.dst_requirement_id} ${row.dst_title ?? ''}` : `${row.src_req_no ?? row.src_requirement_id} ${row.src_title ?? ''}` }}
          </template>
        </el-table-column>
        <el-table-column prop="relation_type" label="类型" width="110" />
      </el-table>
      <el-empty v-if="!relationLoading && !relations.length" description="暂无关联需求" :image-size="60" />
    </el-dialog>

    <el-dialog v-model="statusVisible" :title="`需求状态方案 · ${selectedProductId || '-'}`" width="680px">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 12px"
        title="编码在产品内唯一且创建后不可修改；TODO 为需求创建默认入口不可删除；已被需求引用或为最后一个状态时禁止删除。" />
      <el-alert v-if="statusError" type="error" :closable="false" show-icon :title="statusError" style="margin-bottom: 12px" />

      <el-table :data="statuses" border stripe size="small" max-height="260">
        <el-table-column prop="status_code" label="编码" width="130" />
        <el-table-column prop="status_name" label="名称" min-width="130" />
        <el-table-column label="类别" width="100">
          <template #default="{ row }">{{ categoryLabels[row.category] ?? row.category }}</template>
        </el-table-column>
        <el-table-column label="颜色" width="90">
          <template #default="{ row }">
            <span :style="{ display: 'inline-block', width: '16px', height: '16px', background: row.color || '#ccc', borderRadius: '3px' }" />
          </template>
        </el-table-column>
        <el-table-column prop="sort_no" label="排序" width="80" />
        <el-table-column label="操作" width="140">
          <template #default="{ row }">
            <el-button link type="primary" @click="editStatus(row)">编辑</el-button>
            <el-button link type="danger" @click="removeStatus(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-divider content-position="left">{{ statusEditingId ? '编辑状态' : '新增状态' }}</el-divider>
      <el-form label-width="90px">
        <el-form-item label="编码" required>
          <el-input v-model="statusForm.status_code" :disabled="!!statusEditingId" placeholder="如 BLOCKED，创建后不可改" maxlength="32" />
        </el-form-item>
        <el-form-item label="名称" required><el-input v-model="statusForm.status_name" maxlength="64" /></el-form-item>
        <el-form-item label="类别">
          <el-select v-model="statusForm.category" style="width: 100%">
            <el-option label="未开始" value="todo" />
            <el-option label="进行中" value="doing" />
            <el-option label="已完成" value="done" />
          </el-select>
        </el-form-item>
        <el-form-item label="颜色"><el-color-picker v-model="statusForm.color" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="statusForm.sort_no" :min="1" :max="999" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button v-if="statusEditingId" @click="resetStatusForm">取消编辑</el-button>
        <el-button @click="statusVisible = false">关闭</el-button>
        <el-button type="primary" :loading="statusSaving" @click="submitStatus">{{ statusEditingId ? '保存' : '新增' }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createVisible" title="新建需求" width="580px">
      <el-alert v-if="createError" type="error" :closable="false" show-icon :title="createError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="标题" required><el-input v-model="form.title" maxlength="200" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.req_type" style="width: 100%">
            <el-option label="需求" value="STORY" />
            <el-option label="任务" value="TASK" />
            <el-option label="缺陷" value="BUG" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="form.priority" style="width: 100%">
            <el-option label="P0 最高" value="P0" />
            <el-option label="P1 高" value="P1" />
            <el-option label="P2 中" value="P2" />
            <el-option label="P3 低" value="P3" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人ID"><el-input v-model="form.assignee_id" placeholder="选填" /></el-form-item>
        <el-form-item label="预估工时"><el-input v-model="form.estimate_hours" placeholder="如 16" /></el-form-item>
        <el-form-item label="计划开始">
          <el-date-picker v-model="form.plan_start_at" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" />
        </el-form-item>
        <el-form-item label="计划完成">
          <el-date-picker v-model="form.plan_end_at" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" />
        </el-form-item>
        <el-form-item label="验收标准"><el-input v-model="form.acceptance_criteria" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSaving" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>
