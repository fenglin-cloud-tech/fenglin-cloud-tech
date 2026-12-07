<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PageHeader, GapNotice, StatCard, ID_COLUMN_WIDTH } from '@fenglin/ui-admin'
import { BarChart } from '@fenglin/charts'
import {
  workflowApi,
  type DeployDefinitionRequest,
  type DefinitionView,
  type MonitorStatsResult,
  type WorkflowInstanceDetail,
  type WorkflowStartResult,
  type WorkflowValidationResult,
} from '@/api'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const auth = useAuthStore()
const canManage = computed(() => auth.can('tenant:workflow:def:manage'))
const canMonitor = computed(() => auth.can('tenant:workflow:monitor:view'))

const activeTab = ref('design')

// ---------- 流程定义列表与监控（保留原有能力） ----------
const rows = ref<DefinitionView[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const query = reactive({ category: '', status: '', page: 1, size: 10 })

const stats = ref<MonitorStatsResult | null>(null)
const statsLoading = ref(false)
const statsError = ref('')

const deployVisible = ref(false)
const deploying = ref(false)
const deployError = ref('')
const deployForm = reactive<DeployDefinitionRequest>({
  process_key: '',
  name: '',
  category: '',
  bpmn_xml: '',
  form_key: '',
})

const nodeChart = computed(() => (stats.value?.by_node ?? []).map((item) => ({ label: item.node_key, value: item.count })))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await workflowApi.list(query)
    rows.value = result.records
    total.value = result.total
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  statsLoading.value = true
  statsError.value = ''
  try {
    stats.value = await workflowApi.stats()
  } catch (err) {
    statsError.value = describeError(err)
  } finally {
    statsLoading.value = false
  }
}

function openDeploy() {
  Object.assign(deployForm, { process_key: '', name: '', category: '', bpmn_xml: '', form_key: '' })
  deployError.value = ''
  deployVisible.value = true
}

async function submitDeploy() {
  if (!deployForm.process_key || !deployForm.name || !deployForm.bpmn_xml) {
    deployError.value = '流程标识、名称与 BPMN XML 为必填项'
    return
  }
  deploying.value = true
  deployError.value = ''
  try {
    await workflowApi.deploy({
      ...deployForm,
      category: deployForm.category || undefined,
      form_key: deployForm.form_key || undefined,
    })
    ElMessage.success('流程定义部署成功')
    deployVisible.value = false
    await load()
  } catch (err) {
    deployError.value = describeError(err)
  } finally {
    deploying.value = false
  }
}

// ---------- BPMN 可视化设计器 ----------
type NodeType = 'startEvent' | 'userTask' | 'exclusiveGateway' | 'endEvent'

interface DesignerNode {
  id: string
  type: NodeType
  name: string
  x: number
  y: number
  assignee?: string
}

interface DesignerFlow {
  id: string
  sourceRef: string
  targetRef: string
  name?: string
  condition?: string
}

const NODE_W = 172
const NODE_H = 64
const CANVAS_H = 520

const NODE_LABELS: Record<NodeType, string> = {
  startEvent: '开始事件',
  userTask: '审批任务',
  exclusiveGateway: '排他网关',
  endEvent: '结束事件',
}

const NODE_CLASS: Record<NodeType, string> = {
  startEvent: 'wf-node--start',
  userTask: 'wf-node--task',
  exclusiveGateway: 'wf-node--gateway',
  endEvent: 'wf-node--end',
}

const designerForm = reactive({
  process_key: 'leave_branch',
  name: '条件分支请假流程',
  category: 'HR',
  form_key: 'leave_form',
})

const nodes = ref<DesignerNode[]>([])
const flows = ref<DesignerFlow[]>([])
const selected = ref<{ kind: 'node' | 'flow'; id: string } | null>(null)
const linkSource = ref<string | null>(null)
const canvasRef = ref<HTMLElement | null>(null)
const dragState = ref<{ id: string; dx: number; dy: number } | null>(null)

const designerBusy = ref(false)
const designerError = ref('')
const designerNotice = ref('')
const validation = ref<WorkflowValidationResult | null>(null)
const xmlPreviewVisible = ref(false)

const selectedNode = computed(() =>
  selected.value?.kind === 'node' ? nodes.value.find((item) => item.id === selected.value?.id) ?? null : null,
)
const selectedFlow = computed(() =>
  selected.value?.kind === 'flow' ? flows.value.find((item) => item.id === selected.value?.id) ?? null : null,
)

const edgeList = computed(() =>
  flows.value.map((flow) => {
    const source = nodes.value.find((item) => item.id === flow.sourceRef)
    const target = nodes.value.find((item) => item.id === flow.targetRef)
    if (!source || !target) return null
    return {
      flow,
      x1: source.x + NODE_W / 2,
      y1: source.y + NODE_H / 2,
      x2: target.x + NODE_W / 2,
      y2: target.y + NODE_H / 2,
      mx: (source.x + target.x) / 2 + NODE_W / 2,
      my: (source.y + target.y) / 2 + NODE_H / 2,
    }
  }).filter((item): item is NonNullable<typeof item> => item !== null),
)

function nextId(prefix: string) {
  let index = 1
  while (nodes.value.some((item) => item.id === `${prefix}${index}`)) index += 1
  return `${prefix}${index}`
}

function addNode(type: NodeType) {
  const prefix = type === 'userTask' ? 'task_' : type === 'exclusiveGateway' ? 'gateway_'
    : type === 'startEvent' ? 'start_' : 'end_'
  const id = nextId(prefix)
  const base = nodes.value.length
  nodes.value.push({
    id,
    type,
    name: NODE_LABELS[type],
    x: 80 + (base % 4) * 210,
    y: 60 + Math.floor(base / 4) * 120,
    assignee: type === 'userTask' ? '${approverId}' : undefined,
  })
  selected.value = { kind: 'node', id }
}

function loadExample() {
  nodes.value = [
    { id: 'start', type: 'startEvent', name: '发起', x: 60, y: 220 },
    { id: 'gateway_days', type: 'exclusiveGateway', name: '请假天数判断', x: 300, y: 220 },
    { id: 'task_short', type: 'userTask', name: '组长审批', x: 560, y: 100, assignee: '${approverId}' },
    { id: 'task_long', type: 'userTask', name: '经理审批', x: 560, y: 340, assignee: '${approverId}' },
    { id: 'end', type: 'endEvent', name: '结束', x: 860, y: 220 },
  ]
  flows.value = [
    { id: 'flow_1', sourceRef: 'start', targetRef: 'gateway_days' },
    { id: 'flow_2', sourceRef: 'gateway_days', targetRef: 'task_short', name: '3 天内', condition: '${days <= 3}' },
    { id: 'flow_3', sourceRef: 'gateway_days', targetRef: 'task_long', name: '超过 3 天', condition: '${days > 3}' },
    { id: 'flow_4', sourceRef: 'task_short', targetRef: 'end' },
    { id: 'flow_5', sourceRef: 'task_long', targetRef: 'end' },
  ]
  selected.value = { kind: 'node', id: 'gateway_days' }
  validation.value = null
  designerNotice.value = '已加载条件分支示例：开始 → 排他网关 → 组长/经理审批 → 结束。'
}

function selectNode(node: DesignerNode) {
  if (linkSource.value) {
    if (linkSource.value === node.id) {
      linkSource.value = null
      return
    }
    const id = `flow_${Date.now().toString().slice(-6)}`
    const source = nodes.value.find((item) => item.id === linkSource.value)
    flows.value.push({
      id,
      sourceRef: linkSource.value,
      targetRef: node.id,
      condition: source?.type === 'exclusiveGateway' ? '${days > 0}' : undefined,
    })
    linkSource.value = null
    selected.value = { kind: 'flow', id }
    return
  }
  selected.value = { kind: 'node', id: node.id }
}

function startLink() {
  if (!selectedNode.value) return
  linkSource.value = selectedNode.value.id
  designerNotice.value = `连线模式：请点击目标节点（源节点 ${selectedNode.value.id}）。`
}

function selectFlow(flowId: string) {
  selected.value = { kind: 'flow', id: flowId }
}

function deleteNode(node: DesignerNode) {
  nodes.value = nodes.value.filter((item) => item.id !== node.id)
  flows.value = flows.value.filter((flow) => flow.sourceRef !== node.id && flow.targetRef !== node.id)
  if (selected.value?.id === node.id) selected.value = null
}

function deleteFlow(flow: DesignerFlow) {
  flows.value = flows.value.filter((item) => item.id !== flow.id)
  if (selected.value?.id === flow.id) selected.value = null
}

function startDrag(event: MouseEvent, node: DesignerNode) {
  selected.value = { kind: 'node', id: node.id }
  const rect = canvasRef.value?.getBoundingClientRect()
  if (!rect) return
  dragState.value = { id: node.id, dx: event.clientX - rect.left - node.x, dy: event.clientY - rect.top - node.y }
  window.addEventListener('mousemove', onDrag)
  window.addEventListener('mouseup', endDrag)
}

function onDrag(event: MouseEvent) {
  if (!dragState.value || !canvasRef.value) return
  const rect = canvasRef.value.getBoundingClientRect()
  const node = nodes.value.find((item) => item.id === dragState.value?.id)
  if (!node) return
  node.x = Math.max(0, Math.min(rect.width - NODE_W, event.clientX - rect.left - dragState.value.dx))
  node.y = Math.max(0, Math.min(CANVAS_H - NODE_H, event.clientY - rect.top - dragState.value.dy))
}

function endDrag() {
  dragState.value = null
  window.removeEventListener('mousemove', onDrag)
  window.removeEventListener('mouseup', endDrag)
}

const ID_PATTERN = /^[A-Za-z_][A-Za-z0-9_]*$/

function escapeXml(value: string) {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;')
}

function buildBpmnXml() {
  const processKey = designerForm.process_key.trim()
  const processName = escapeXml(designerForm.name.trim() || processKey)
  const lines: string[] = []
  lines.push('<?xml version="1.0" encoding="UTF-8"?>')
  lines.push('<definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"')
  lines.push('             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"')
  lines.push('             xmlns:flowable="http://flowable.org/bpmn"')
  lines.push('             targetNamespace="http://fenglin.com/workflow">')
  lines.push(`  <process id="${escapeXml(processKey)}" name="${processName}" isExecutable="true">`)
  for (const node of nodes.value) {
    const id = escapeXml(node.id)
    const name = escapeXml(node.name || node.id)
    if (node.type === 'userTask') {
      const assignee = node.assignee?.trim()
      lines.push(assignee
        ? `    <userTask id="${id}" name="${name}" flowable:assignee="${escapeXml(assignee)}"/>`
        : `    <userTask id="${id}" name="${name}"/>`)
    } else {
      lines.push(`    <${node.type} id="${id}" name="${name}"/>`)
    }
  }
  for (const flow of flows.value) {
    const condition = flow.condition?.trim()
    if (condition) {
      const cdata = condition.replace(/\]\]>/g, ']]]]><![CDATA[>')
      lines.push(`    <sequenceFlow id="${escapeXml(flow.id)}" sourceRef="${escapeXml(flow.sourceRef)}" targetRef="${escapeXml(flow.targetRef)}">`)
      lines.push(`      <conditionExpression xsi:type="tFormalExpression"><![CDATA[${cdata}]]></conditionExpression>`)
      lines.push('    </sequenceFlow>')
    } else {
      lines.push(`    <sequenceFlow id="${escapeXml(flow.id)}" sourceRef="${escapeXml(flow.sourceRef)}" targetRef="${escapeXml(flow.targetRef)}"/>`)
    }
  }
  lines.push('  </process>')
  lines.push('</definitions>')
  return lines.join('\n')
}

const bpmnXml = computed(() => buildBpmnXml())

function localCheck(): string | null {
  if (!/^[A-Za-z0-9_]{1,128}$/.test(designerForm.process_key.trim())) {
    return '流程标识需为 1~128 位字母、数字或下划线'
  }
  const nodeIds = new Set<string>()
  for (const node of nodes.value) {
    if (!ID_PATTERN.test(node.id)) return `节点 ID 非法：${node.id}`
    if (nodeIds.has(node.id)) return `节点 ID 重复：${node.id}`
    nodeIds.add(node.id)
  }
  for (const flow of flows.value) {
    if (!ID_PATTERN.test(flow.id)) return `连线 ID 非法：${flow.id}`
    if (!nodeIds.has(flow.sourceRef) || !nodeIds.has(flow.targetRef)) {
      return `连线 ${flow.id} 引用了不存在的节点`
    }
  }
  return null
}

async function validateFlow() {
  const local = localCheck()
  designerError.value = local ?? ''
  validation.value = null
  if (local) return
  designerBusy.value = true
  try {
    validation.value = await workflowApi.validate({
      process_key: designerForm.process_key.trim(),
      bpmn_xml: bpmnXml.value,
    })
    if (validation.value.valid) {
      ElMessage.success('校验通过')
    }
  } catch (err) {
    designerError.value = describeError(err)
  } finally {
    designerBusy.value = false
  }
}

async function saveDraft() {
  const local = localCheck()
  if (local) {
    designerError.value = local
    return
  }
  designerBusy.value = true
  designerError.value = ''
  designerNotice.value = ''
  try {
    await workflowApi.saveDraft({
      process_key: designerForm.process_key.trim(),
      name: designerForm.name.trim(),
      category: designerForm.category.trim() || undefined,
      bpmn_xml: bpmnXml.value,
      form_key: designerForm.form_key.trim() || undefined,
    })
    designerNotice.value = '草稿已保存到 hub_wf_definition（DRAFT），未部署到 Flowable。'
    ElMessage.success('草稿已保存')
    await load()
  } catch (err) {
    designerError.value = describeError(err)
  } finally {
    designerBusy.value = false
  }
}

async function publishFlow() {
  const local = localCheck()
  if (local) {
    designerError.value = local
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认发布流程「${designerForm.name || designerForm.process_key}」？发布后该版本可被发起。`,
      '发布确认',
      { type: 'warning' },
    )
  } catch {
    return
  }
  designerBusy.value = true
  designerError.value = ''
  try {
    const result = await workflowApi.deploy({
      process_key: designerForm.process_key.trim(),
      name: designerForm.name.trim(),
      category: designerForm.category.trim() || undefined,
      bpmn_xml: bpmnXml.value,
      form_key: designerForm.form_key.trim() || undefined,
    })
    designerNotice.value = `发布成功：${result.process_key} v${result.def_version}（${result.status}）`
    ElMessage.success(`发布成功，版本 v${result.def_version}`)
    await load()
    await loadStats()
  } catch (err) {
    designerError.value = describeError(err)
  } finally {
    designerBusy.value = false
  }
}

async function loadDraft() {
  const processKey = designerForm.process_key.trim()
  if (!processKey) {
    designerError.value = '请先填写流程标识'
    return
  }
  designerBusy.value = true
  designerError.value = ''
  try {
    const draft = await workflowApi.draft(processKey)
    if (!draft) {
      designerNotice.value = `未找到 ${processKey} 的草稿`
      return
    }
    designerForm.name = draft.name || designerForm.name
    designerForm.category = draft.category || designerForm.category
    designerForm.form_key = draft.form_key || designerForm.form_key
    if (draft.bpmn_xml && parseBpmn(draft.bpmn_xml)) {
      designerNotice.value = `已加载草稿 v${draft.def_version}（${draft.status}）`
    } else {
      designerNotice.value = '草稿已加载，但未能解析为画布节点，请使用 XML 预览核对。'
    }
  } catch (err) {
    designerError.value = describeError(err)
  } finally {
    designerBusy.value = false
  }
}

function parseBpmn(xml: string): boolean {
  try {
    const doc = new DOMParser().parseFromString(xml, 'application/xml')
    if (doc.getElementsByTagName('parsererror').length) return false
    const processes = doc.getElementsByTagNameNS('*', 'process')
    if (!processes.length) return false
    const process = processes[0]
    const parsedNodes: DesignerNode[] = []
    const parsedFlows: DesignerFlow[] = []
    const types = new Set(['startEvent', 'userTask', 'exclusiveGateway', 'endEvent'])
    let index = 0
    Array.from(process.children).forEach((element) => {
      const local = element.localName
      if (local === 'sequenceFlow') {
        const condition = element.getElementsByTagNameNS('*', 'conditionExpression')[0]?.textContent?.trim()
        parsedFlows.push({
          id: element.getAttribute('id') || `flow_${index + 1}`,
          sourceRef: element.getAttribute('sourceRef') || '',
          targetRef: element.getAttribute('targetRef') || '',
          name: element.getAttribute('name') || undefined,
          condition: condition || undefined,
        })
        return
      }
      if (!local || !types.has(local)) return
      const type = local as NodeType
      parsedNodes.push({
        id: element.getAttribute('id') || `${local}_${index + 1}`,
        type,
        name: element.getAttribute('name') || NODE_LABELS[type],
        x: 60 + (index % 4) * 220,
        y: 60 + Math.floor(index / 4) * 130,
        assignee: element.getAttributeNS('http://flowable.org/bpmn', 'assignee') || undefined,
      })
      index += 1
    })
    if (!parsedNodes.length) return false
    nodes.value = parsedNodes
    flows.value = parsedFlows
    selected.value = null
    validation.value = null
    return true
  } catch {
    return false
  }
}

function editDefinition(row: DefinitionView) {
  designerForm.process_key = row.process_key
  designerForm.name = row.name
  designerForm.category = row.category || ''
  designerForm.form_key = row.form_key || ''
  activeTab.value = 'design'
  void loadDraft()
}

// ---------- 版本与回滚 ----------
const versionsVisible = ref(false)
const versionsLoading = ref(false)
const versionsError = ref('')
const versions = ref<DefinitionView[]>([])
const versionsProcessKey = ref('')

async function openVersions(row: DefinitionView) {
  versionsProcessKey.value = row.process_key
  versionsVisible.value = true
  versionsLoading.value = true
  versionsError.value = ''
  try {
    versions.value = await workflowApi.versions(row.process_key)
  } catch (err) {
    versionsError.value = describeError(err)
  } finally {
    versionsLoading.value = false
  }
}

async function doRollback(row: DefinitionView) {
  try {
    await ElMessageBox.confirm(
      `确认回滚流程「${row.process_key}」到 v${row.def_version}？将重新部署该版本 BPMN 并恢复为 PUBLISHED。`,
      '回滚确认',
      { type: 'warning' },
    )
    await workflowApi.rollback(row.definition_id)
    ElMessage.success(`已回滚到 v${row.def_version}`)
    versionsVisible.value = false
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

// ---------- 发起测试实例（验证条件分支） ----------
const testVisible = ref(false)
const testBusy = ref(false)
const testError = ref('')
const testForm = reactive({
  process_key: 'leave_branch',
  title: '条件分支真实验证',
  approver_id: auth.user?.user_id ?? '',
  days: 2,
})
const testResult = ref<WorkflowStartResult | null>(null)
const testDetail = ref<WorkflowInstanceDetail | null>(null)

function openTest(row?: DefinitionView) {
  testForm.process_key = row?.process_key ?? designerForm.process_key
  testForm.title = `${row?.name ?? designerForm.name} 条件分支验证`
  testForm.approver_id = auth.user?.user_id ?? ''
  testForm.days = 2
  testResult.value = null
  testDetail.value = null
  testError.value = ''
  testVisible.value = true
}

async function runTest() {
  if (!testForm.process_key || !testForm.approver_id) {
    testError.value = '流程标识与审批人用户 ID 为必填项'
    return
  }
  testBusy.value = true
  testError.value = ''
  testResult.value = null
  testDetail.value = null
  try {
    const started = await workflowApi.start({
      process_key: testForm.process_key,
      business_key: `B8-${Date.now()}`,
      business_type: 'workflow.branch.test',
      title: testForm.title,
      form_data: {
        approverId: testForm.approver_id,
        days: Number(testForm.days),
      },
    })
    testResult.value = started
    testDetail.value = await workflowApi.instanceDetail(started.instance_id)
  } catch (err) {
    testError.value = describeError(err)
  } finally {
    testBusy.value = false
  }
}

async function terminateTest() {
  if (!testResult.value) return
  try {
    await workflowApi.terminate(testResult.value.instance_id, 'B8 conditional branch verification cleanup')
    ElMessage.success('测试实例已终止')
    testDetail.value = await workflowApi.instanceDetail(testResult.value.instance_id)
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

onMounted(() => {
  loadExample()
  void load()
  void loadStats()
})
</script>

<template>
  <div>
    <PageHeader module="工作流中台 · A-16/A-17" title="流程中心" description="可视化流程设计、草稿/发布/回滚、条件分支实例验证与监控。">
      <template #actions>
        <el-button @click="load(); loadStats()">刷新</el-button>
      </template>
    </PageHeader>

    <GapNotice
      :items="[
        'A-16 流程设计器：可视化画布生成 BPMN XML，草稿存 hub_wf_definition(DRAFT)，发布时转 PUBLISHED 并部署到 Flowable。',
        '条件分支使用 exclusiveGateway + conditionExpression，条件变量来自发起时的 form_data。',
        'A-17 流程监控仅为统计聚合接口；实例明细使用 HUB-API-701 实例详情接口。',
        '读接口权限：tenant:workflow:def:manage=' + (canManage ? '具备' : '缺失') + '，tenant:workflow:monitor:view=' + (canMonitor ? '具备' : '缺失') + '。',
      ]"
    />

    <div class="fl-grid fl-grid--4" style="margin-bottom: 16px">
      <StatCard label="运行中" :value="stats?.running ?? '—'" :loading="statsLoading" hint="monitor/stats" />
      <StatCard label="已完成" :value="stats?.completed ?? '—'" :loading="statsLoading" tone="success" hint="monitor/stats" />
      <StatCard label="超时" :value="stats?.timeout ?? '—'" :loading="statsLoading" tone="warning" hint="monitor/stats" />
      <StatCard
        label="平均耗时"
        :value="stats ? `${stats.avg_duration_minutes.toFixed(1)} 分钟` : '—'"
        :loading="statsLoading"
        hint="monitor/stats"
      />
    </div>

    <el-alert v-if="statsError" type="warning" :closable="false" show-icon :title="`监控统计不可用：${statsError}`" style="margin-bottom: 16px" />

    <el-tabs v-model="activeTab">
      <el-tab-pane label="可视化设计" name="design">
        <div class="fl-card">
          <div class="fl-toolbar wf-toolbar">
            <el-input v-model="designerForm.process_key" placeholder="流程标识" style="width: 180px" />
            <el-input v-model="designerForm.name" placeholder="流程名称" style="width: 200px" />
            <el-input v-model="designerForm.category" placeholder="分类" style="width: 110px" />
            <el-input v-model="designerForm.form_key" placeholder="表单键" style="width: 130px" />
            <el-button @click="loadExample">示例模板</el-button>
            <el-button :loading="designerBusy" @click="loadDraft">加载草稿</el-button>
            <el-button :loading="designerBusy" @click="validateFlow">校验</el-button>
            <el-button v-perm="'tenant:workflow:def:manage'" :loading="designerBusy" type="primary" plain @click="saveDraft">保存草稿</el-button>
            <el-button v-perm="'tenant:workflow:def:manage'" :loading="designerBusy" type="success" @click="publishFlow">发布</el-button>
            <el-button @click="openTest()">发起测试</el-button>
            <el-button @click="xmlPreviewVisible = true">XML 预览</el-button>
          </div>

          <el-alert v-if="designerError" type="error" :closable="false" show-icon :title="designerError" style="margin-bottom: 12px" />
          <el-alert v-else-if="designerNotice" type="success" :closable="false" show-icon :title="designerNotice" style="margin-bottom: 12px" />
          <el-alert v-if="linkSource" type="warning" :closable="false" show-icon :title="`连线模式：点击目标节点完成连线（源节点 ${linkSource}）`" style="margin-bottom: 12px" />
          <el-alert
            v-if="validation"
            :type="validation.valid ? 'success' : 'error'"
            :closable="false"
            show-icon
            :title="validation.valid ? `校验通过：${validation.node_count} 个节点 / ${validation.sequence_flow_count} 条连线` : validation.errors.join('；')"
            style="margin-bottom: 12px"
          />

          <div class="wf-designer">
            <div class="wf-palette">
              <div class="wf-palette-title">节点面板</div>
              <el-button class="wf-palette-btn" @click="addNode('startEvent')">开始事件</el-button>
              <el-button class="wf-palette-btn" @click="addNode('userTask')">审批任务</el-button>
              <el-button class="wf-palette-btn" @click="addNode('exclusiveGateway')">排他网关</el-button>
              <el-button class="wf-palette-btn" @click="addNode('endEvent')">结束事件</el-button>
              <div class="wf-palette-tip">拖动节点调整位置；选中节点后可从此节点连线。</div>
            </div>

            <div ref="canvasRef" class="wf-canvas" :style="{ height: `${CANVAS_H}px` }">
              <svg class="wf-edges" width="100%" :height="CANVAS_H">
                <defs>
                  <marker id="wf-arrow" markerWidth="10" markerHeight="10" refX="9" refY="3" orient="auto" markerUnits="strokeWidth">
                    <path d="M0,0 L0,6 L9,3 z" fill="#64748b" />
                  </marker>
                </defs>
                <g v-for="edge in edgeList" :key="edge.flow.id">
                  <line
                    :x1="edge.x1"
                    :y1="edge.y1"
                    :x2="edge.x2"
                    :y2="edge.y2"
                    :stroke="selected?.kind === 'flow' && selected.id === edge.flow.id ? '#2563eb' : '#94a3b8'"
                    :stroke-width="selected?.kind === 'flow' && selected.id === edge.flow.id ? 3 : 2"
                    marker-end="url(#wf-arrow)"
                  />
                  <line
                    :x1="edge.x1"
                    :y1="edge.y1"
                    :x2="edge.x2"
                    :y2="edge.y2"
                    stroke="transparent"
                    stroke-width="14"
                    class="wf-edge-hit"
                    @click="selectFlow(edge.flow.id)"
                  />
                  <text v-if="edge.flow.condition || edge.flow.name" :x="edge.mx" :y="edge.my - 8" class="wf-edge-label">
                    {{ edge.flow.name || edge.flow.condition }}
                  </text>
                </g>
              </svg>

              <div
                v-for="node in nodes"
                :key="node.id"
                class="wf-node"
                :class="[NODE_CLASS[node.type], { 'wf-node--selected': selected?.kind === 'node' && selected.id === node.id }]"
                :style="{ left: `${node.x}px`, top: `${node.y}px`, width: `${NODE_W}px`, height: `${NODE_H}px` }"
                @mousedown.stop="startDrag($event, node)"
                @click.stop="selectNode(node)"
              >
                <div class="wf-node-type">{{ NODE_LABELS[node.type] }}</div>
                <div class="wf-node-name">{{ node.name || node.id }}</div>
                <div class="wf-node-id">{{ node.id }}</div>
              </div>
            </div>

            <div class="wf-props">
              <div class="wf-palette-title">属性面板</div>
              <template v-if="selectedNode">
                <el-form label-position="top" size="small">
                  <el-form-item label="节点 ID">
                    <el-input v-model="selectedNode.id" />
                  </el-form-item>
                  <el-form-item label="节点名称">
                    <el-input v-model="selectedNode.name" />
                  </el-form-item>
                  <el-form-item label="节点类型">
                    <el-tag>{{ NODE_LABELS[selectedNode.type] }}</el-tag>
                  </el-form-item>
                  <el-form-item v-if="selectedNode.type === 'userTask'" label="办理人表达式">
                    <el-input v-model="selectedNode.assignee" placeholder="${approverId}" />
                  </el-form-item>
                </el-form>
                <el-button type="primary" plain style="width: 100%" @click="startLink">从此节点连线</el-button>
                <el-button type="danger" plain style="width: 100%; margin: 8px 0 0" @click="deleteNode(selectedNode)">删除节点</el-button>
              </template>
              <template v-else-if="selectedFlow">
                <el-form label-position="top" size="small">
                  <el-form-item label="连线 ID">
                    <el-input v-model="selectedFlow.id" />
                  </el-form-item>
                  <el-form-item label="连线名称">
                    <el-input v-model="selectedFlow.name" />
                  </el-form-item>
                  <el-form-item label="源节点 → 目标节点">
                    <el-tag>{{ selectedFlow.sourceRef }} → {{ selectedFlow.targetRef }}</el-tag>
                  </el-form-item>
                  <el-form-item label="条件表达式（条件分支必填）">
                    <el-input v-model="selectedFlow.condition" placeholder="${days > 3}" />
                  </el-form-item>
                </el-form>
                <el-button type="danger" plain style="width: 100%" @click="deleteFlow(selectedFlow)">删除连线</el-button>
              </template>
              <el-empty v-else description="选择节点或连线查看属性" :image-size="60" />
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="流程定义" name="definitions">
        <div class="fl-card">
          <div class="fl-toolbar">
            <el-input v-model="query.category" placeholder="流程分类" clearable style="width: 180px" @keyup.enter="load" />
            <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px">
              <el-option label="DRAFT" value="DRAFT" />
              <el-option label="PUBLISHED" value="PUBLISHED" />
              <el-option label="SUSPENDED" value="SUSPENDED" />
            </el-select>
            <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
            <el-button v-perm="'tenant:workflow:def:manage'" @click="openDeploy">部署 XML</el-button>
          </div>
          <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />
          <el-table :data="rows" v-loading="loading" border stripe>
            <el-table-column prop="definition_id" label="定义 ID" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
            <el-table-column prop="process_key" label="流程标识" min-width="170" />
            <el-table-column prop="name" label="名称" min-width="160" />
            <el-table-column prop="category" label="分类" width="100" />
            <el-table-column prop="def_version" label="版本" width="70" />
            <el-table-column prop="status" label="状态" width="110" />
            <el-table-column prop="form_key" label="表单键" width="130" />
            <el-table-column label="创建时间" width="180">
              <template #default="{ row }">{{ row.created_at ? new Date(row.created_at).toLocaleString() : '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="editDefinition(row)">设计</el-button>
                <el-button link @click="openVersions(row)">版本</el-button>
                <el-button link type="success" @click="openTest(row)">发起测试</el-button>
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
      </el-tab-pane>

      <el-tab-pane label="监控" name="monitor">
        <div class="fl-card">
          <div class="fl-section-title">
            <span>节点耗时分布</span>
            <span class="fl-muted">按节点实例数</span>
          </div>
          <BarChart :data="nodeChart" :height="260" empty-text="暂无节点统计数据或接口不可用" />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="deployVisible" title="部署流程定义（XML）" width="760px">
      <el-alert v-if="deployError" type="error" :closable="false" show-icon :title="deployError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="流程标识" required><el-input v-model="deployForm.process_key" placeholder="例如 leave_apply" /></el-form-item>
        <el-form-item label="流程名称" required><el-input v-model="deployForm.name" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="deployForm.category" placeholder="可选" /></el-form-item>
        <el-form-item label="表单键"><el-input v-model="deployForm.form_key" placeholder="可选" /></el-form-item>
        <el-form-item label="BPMN XML" required>
          <el-input v-model="deployForm.bpmn_xml" type="textarea" :rows="14" class="fl-mono" placeholder="<?xml version=&quot;1.0&quot; encoding=&quot;UTF-8&quot;?> ..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deployVisible = false">取消</el-button>
        <el-button type="primary" :loading="deploying" @click="submitDeploy">部署</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="versionsVisible" title="版本与回滚" width="720px">
      <div class="fl-muted" style="margin-bottom: 12px">流程：{{ versionsProcessKey }}</div>
      <el-alert v-if="versionsError" type="error" :closable="false" show-icon :title="versionsError" style="margin-bottom: 12px" />
      <el-table :data="versions" v-loading="versionsLoading" border size="small" max-height="420">
        <el-table-column prop="def_version" label="版本" width="80" />
        <el-table-column prop="status" label="状态" width="110" />
        <el-table-column prop="name" label="名称" min-width="140" />
        <el-table-column label="创建时间" width="180">
          <template #default="{ row }">{{ row.created_at ? new Date(row.created_at).toLocaleString() : '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button v-if="row.status !== 'PUBLISHED'" v-perm="'tenant:workflow:def:manage'" link type="warning" @click="doRollback(row)">回滚</el-button>
            <span v-else class="fl-muted">当前</span>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="testVisible" title="发起测试实例（验证条件分支）" width="820px">
      <el-alert v-if="testError" type="error" :closable="false" show-icon :title="testError" style="margin-bottom: 12px" />
      <el-form label-width="110px">
        <el-form-item label="流程标识"><el-input v-model="testForm.process_key" /></el-form-item>
        <el-form-item label="标题"><el-input v-model="testForm.title" /></el-form-item>
        <el-form-item label="审批人用户 ID"><el-input v-model="testForm.approver_id" placeholder="用于 ${approverId} 表达式" /></el-form-item>
        <el-form-item label="请假天数 days"><el-input-number v-model="testForm.days" :min="0" /></el-form-item>
      </el-form>
      <div class="fl-toolbar" style="margin-bottom: 12px">
        <el-button type="primary" :loading="testBusy" @click="runTest">发起实例</el-button>
        <el-button v-if="testResult && testResult.status === 'RUNNING'" @click="terminateTest">终止测试实例</el-button>
      </div>
      <template v-if="testResult">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="实例 ID">{{ testResult.instance_id }}</el-descriptions-item>
          <el-descriptions-item label="实例号">{{ testResult.instance_no }}</el-descriptions-item>
          <el-descriptions-item label="实例状态">{{ testResult.status }}</el-descriptions-item>
          <el-descriptions-item label="首个任务 ID">{{ testResult.first_task_id || '-' }}</el-descriptions-item>
        </el-descriptions>
      </template>
      <template v-if="testDetail">
        <h4 style="margin: 16px 0 8px; font-size: 13px">实际节点轨迹（条件分支走向）</h4>
        <el-table :data="testDetail.nodes" border size="small">
          <el-table-column prop="node_key" label="节点标识" width="140" />
          <el-table-column prop="node_name" label="节点名称" min-width="140" />
          <el-table-column prop="status" label="状态" width="90" />
          <el-table-column prop="handler" label="办理人" width="130" />
        </el-table>
      </template>
    </el-dialog>

    <el-dialog v-model="xmlPreviewVisible" title="生成的 BPMN XML" width="820px">
      <pre class="fl-pre" style="max-height: 520px">{{ bpmnXml }}</pre>
    </el-dialog>
  </div>
</template>

<style scoped>
.wf-toolbar {
  flex-wrap: wrap;
  gap: 8px;
}
.wf-designer {
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr) 260px;
  gap: 12px;
  margin-top: 8px;
}
.wf-palette {
  border: 1px solid var(--fl-color-border, #e5e7eb);
  border-radius: 8px;
  padding: 10px;
  background: #f8fafc;
}
.wf-palette-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.wf-palette-btn {
  width: 100%;
  margin: 0 0 8px;
}
.wf-palette-tip {
  color: var(--fl-color-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}
.wf-canvas {
  position: relative;
  overflow: hidden;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  background-color: #ffffff;
  background-image: radial-gradient(#e2e8f0 1px, transparent 1px);
  background-size: 18px 18px;
}
.wf-edges {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.wf-edge-hit {
  pointer-events: stroke;
  cursor: pointer;
}
.wf-edge-label {
  font-size: 11px;
  fill: #475569;
  text-anchor: middle;
}
.wf-node {
  position: absolute;
  z-index: 2;
  box-sizing: border-box;
  padding: 8px 10px;
  border-radius: 10px;
  border: 2px solid #cbd5e1;
  background: #fff;
  cursor: grab;
  user-select: none;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.08);
}
.wf-node--selected {
  border-color: #2563eb;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.18);
}
.wf-node--start {
  border-color: #16a34a;
}
.wf-node--task {
  border-color: #2563eb;
}
.wf-node--gateway {
  border-color: #d97706;
  transform: rotate(0deg);
}
.wf-node--end {
  border-color: #dc2626;
}
.wf-node-type {
  font-size: 11px;
  color: #64748b;
}
.wf-node-name {
  font-size: 13px;
  font-weight: 600;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wf-node-id {
  font-size: 11px;
  color: #94a3b8;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wf-props {
  border: 1px solid var(--fl-color-border, #e5e7eb);
  border-radius: 8px;
  padding: 10px;
  background: #f8fafc;
}
h4 {
  margin: 16px 0 8px;
  font-size: 13px;
}
</style>
