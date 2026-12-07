<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PageHeader, StatCard } from '@fenglin/ui-admin'
import { gatewayApi, type GatewayRoutePredicate, type GatewayRouteView, type GatewayRuleView } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const auth = useAuthStore()
const canWrite = auth.can('hub:gw:route:write')

const routes = ref<GatewayRouteView[]>([])
const rules = ref<GatewayRuleView[]>([])
const loading = ref(false)
const error = ref('')

const healthLoading = ref(false)
const healthError = ref('')
const health = ref<{ status: string; components?: Record<string, unknown> } | null>(null)
const latency = ref<number | null>(null)
const checkedAt = ref('')

const publishedCount = computed(() => routes.value.filter((row) => row.status === 'PUBLISHED').length)
const dirtyCount = computed(() => routes.value.filter((row) => row.dirty).length)
const activeRules = computed(() => rules.value.filter((row) => row.enabled).length)

const statusTag = computed(() => {
  if (healthError.value) return 'danger'
  if (!health.value) return 'info'
  return health.value.status === 'UP' ? 'success' : 'warning'
})

const statusText = computed(() => {
  if (healthLoading.value) return '检测中'
  if (healthError.value) return '不可达'
  return health.value?.status ?? '未检测'
})

async function checkHealth() {
  healthLoading.value = true
  healthError.value = ''
  const start = performance.now()
  try {
    health.value = await gatewayApi.health()
    latency.value = Math.round(performance.now() - start)
    checkedAt.value = new Date().toLocaleString()
  } catch (err) {
    health.value = null
    latency.value = null
    healthError.value = describeError(err)
  } finally {
    healthLoading.value = false
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [routeList, ruleList] = await Promise.all([gatewayApi.routes(), gatewayApi.rules()])
    routes.value = routeList
    rules.value = ruleList
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

// ---------- 路由编辑 ----------

const routeVisible = ref(false)
const routeEditing = ref<GatewayRouteView | null>(null)
const routeSubmitting = ref(false)
const routeError = ref('')
const routeForm = reactive({
  route_id: '',
  uri: '',
  sort_order: 0,
  enabled: true,
  predicates: '[]',
  filters: '[]',
})

function openCreateRoute() {
  routeEditing.value = null
  routeError.value = ''
  Object.assign(routeForm, {
    route_id: '',
    uri: '',
    sort_order: 0,
    enabled: true,
    predicates: '[\n  { "name": "Path", "args": { "pattern": "/api/example/**" } }\n]',
    filters: '[]',
  })
  routeVisible.value = true
}

function openEditRoute(row: GatewayRouteView) {
  routeEditing.value = row
  routeError.value = ''
  Object.assign(routeForm, {
    route_id: row.route_id,
    uri: row.uri,
    sort_order: row.sort_order,
    enabled: row.enabled,
    predicates: JSON.stringify(row.predicates, null, 2),
    filters: JSON.stringify(row.filters, null, 2),
  })
  routeVisible.value = true
}

function parsePredicates(text: string, label: string): GatewayRoutePredicate[] {
  let parsed: unknown
  try {
    parsed = JSON.parse(text || '[]')
  } catch {
    throw new Error(`${label} 不是合法 JSON`)
  }
  if (!Array.isArray(parsed)) throw new Error(`${label} 必须是数组`)
  return parsed as GatewayRoutePredicate[]
}

async function submitRoute() {
  routeError.value = ''
  if (!routeForm.uri.trim()) {
    routeError.value = '目标地址不能为空'
    return
  }
  if (!routeEditing.value && !routeForm.route_id.trim()) {
    routeError.value = '路由 ID 不能为空'
    return
  }
  let predicates: GatewayRoutePredicate[]
  let filters: GatewayRoutePredicate[]
  try {
    predicates = parsePredicates(routeForm.predicates, '谓词')
    filters = parsePredicates(routeForm.filters, '过滤器')
  } catch (err) {
    routeError.value = (err as Error).message
    return
  }
  routeSubmitting.value = true
  try {
    if (routeEditing.value) {
      await gatewayApi.updateRoute(routeEditing.value.id, {
        uri: routeForm.uri.trim(),
        predicates,
        filters,
        sort_order: routeForm.sort_order,
        enabled: routeForm.enabled,
      })
      ElMessage.success('草稿已保存，发布后才会生效')
    } else {
      await gatewayApi.createRoute({
        route_id: routeForm.route_id.trim(),
        uri: routeForm.uri.trim(),
        predicates,
        filters,
        sort_order: routeForm.sort_order,
        enabled: routeForm.enabled,
      })
      ElMessage.success('路由草稿已创建')
    }
    routeVisible.value = false
    await load()
  } catch (err) {
    routeError.value = describeError(err)
  } finally {
    routeSubmitting.value = false
  }
}

async function publishRoute(row: GatewayRouteView) {
  try {
    await ElMessageBox.confirm(
      `发布「${row.route_id}」后，当前草稿将立即热更新到网关（约 1 秒生效）。是否继续？`,
      '发布路由',
      { confirmButtonText: '发布', cancelButtonText: '取消' },
    )
    await gatewayApi.publishRoute(row.id)
    ElMessage.success('发布成功，网关已开始热刷新')
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

async function rollbackRoute(row: GatewayRouteView) {
  try {
    await ElMessageBox.confirm(
      `回滚「${row.route_id}」将恢复上一版发布配置，并把草稿同步为上一版。是否继续？`,
      '回滚路由',
      { confirmButtonText: '回滚', cancelButtonText: '取消', type: 'warning' },
    )
    await gatewayApi.rollbackRoute(row.id)
    ElMessage.success('回滚成功')
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

async function removeRoute(row: GatewayRouteView) {
  try {
    await ElMessageBox.confirm(
      `删除「${row.route_id}」后，若已发布将立即从网关快照移除。是否继续？`,
      '删除路由',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
    await gatewayApi.deleteRoute(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

// ---------- 规则编辑 ----------

const ruleVisible = ref(false)
const ruleEditing = ref<GatewayRuleView | null>(null)
const ruleSubmitting = ref(false)
const ruleError = ref('')
const ruleForm = reactive({
  rule_type: 'GRAY' as 'GRAY' | 'RATE_LIMIT',
  route_id: '',
  match_header: 'X-Gray-Tag',
  match_value: '',
  target_uri: '',
  match_path: '',
  method: '',
  qps: 1,
  enabled: true,
})

function openCreateRule() {
  ruleEditing.value = null
  ruleError.value = ''
  Object.assign(ruleForm, {
    rule_type: 'GRAY',
    route_id: '',
    match_header: 'X-Gray-Tag',
    match_value: '',
    target_uri: '',
    match_path: '',
    method: '',
    qps: 1,
    enabled: true,
  })
  ruleVisible.value = true
}

function openEditRule(row: GatewayRuleView) {
  ruleEditing.value = row
  ruleError.value = ''
  Object.assign(ruleForm, {
    rule_type: row.rule_type,
    route_id: row.route_id ?? '',
    match_header: row.match_header ?? 'X-Gray-Tag',
    match_value: row.match_value ?? '',
    target_uri: row.target_uri ?? '',
    match_path: row.match_path ?? '',
    method: row.method ?? '',
    qps: row.qps ?? 1,
    enabled: row.enabled,
  })
  ruleVisible.value = true
}

async function submitRule() {
  ruleError.value = ''
  if (ruleForm.rule_type === 'GRAY') {
    if (!ruleForm.route_id.trim() || !ruleForm.match_value.trim() || !ruleForm.target_uri.trim()) {
      ruleError.value = '灰度规则需要路由 ID、匹配值与目标地址'
      return
    }
  } else if (!ruleForm.match_path.trim() || !ruleForm.qps || ruleForm.qps <= 0) {
    ruleError.value = '限流规则需要路径前缀与大于 0 的 QPS'
    return
  }
  ruleSubmitting.value = true
  try {
    const body =
      ruleForm.rule_type === 'GRAY'
        ? {
            rule_type: 'GRAY' as const,
            route_id: ruleForm.route_id.trim(),
            match_header: ruleForm.match_header.trim() || 'X-Gray-Tag',
            match_value: ruleForm.match_value.trim(),
            target_uri: ruleForm.target_uri.trim(),
            enabled: ruleForm.enabled,
          }
        : {
            rule_type: 'RATE_LIMIT' as const,
            match_path: ruleForm.match_path.trim(),
            method: ruleForm.method.trim() || undefined,
            qps: ruleForm.qps,
            enabled: ruleForm.enabled,
          }
    if (ruleEditing.value) {
      await gatewayApi.updateRule(ruleEditing.value.id, body)
      ElMessage.success('规则已更新')
    } else {
      await gatewayApi.createRule(body)
      ElMessage.success('规则已创建')
    }
    ruleVisible.value = false
    await load()
  } catch (err) {
    ruleError.value = describeError(err)
  } finally {
    ruleSubmitting.value = false
  }
}

async function removeRule(row: GatewayRuleView) {
  try {
    await ElMessageBox.confirm('删除后该规则将立即从网关快照移除。是否继续？', '删除规则', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
    await gatewayApi.deleteRule(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

function predicateSummary(row: GatewayRouteView): string {
  if (!row.predicates.length) return '-'
  return row.predicates
    .map((predicate) => {
      const args = Object.values(predicate.args ?? {}).join(',')
      return args ? `${predicate.name}=${args}` : predicate.name
    })
    .join('；')
}

function ruleSummary(row: GatewayRuleView): string {
  if (row.rule_type === 'GRAY') {
    return `${row.route_id} · ${row.match_header ?? 'X-Gray-Tag'}=${row.match_value} → ${row.target_uri}`
  }
  return `${row.match_path}${row.method ? ` [${row.method}]` : ''} · ${row.qps} QPS`
}

onMounted(() => {
  void load()
  void checkHealth()
})
</script>

<template>
  <div>
    <PageHeader module="网关治理 · 平台底座" title="网关治理" description="路由草稿/发布/回滚与灰度、限流规则管理，发布后网关约 1 秒内热刷新。">
      <template #actions>
        <el-button @click="load">刷新</el-button>
        <el-button v-if="canWrite" type="primary" @click="openCreateRoute">新建路由</el-button>
      </template>
    </PageHeader>

    <div class="fl-grid fl-grid--4">
      <StatCard label="路由条目" :value="String(routes.length)" hint="含草稿与已发布" />
      <StatCard label="已发布" :value="String(publishedCount)" hint="进入网关快照" />
      <StatCard label="未发布变更" :value="String(dirtyCount)" hint="草稿与发布配置不一致" />
      <StatCard label="启用规则" :value="String(activeRules)" hint="灰度 + 限流" />
    </div>

    <el-alert
      v-if="error"
      type="error"
      :closable="false"
      show-icon
      :title="`网关配置加载失败：${error}`"
      style="margin-bottom: 16px"
    />

    <div class="fl-card">
      <div class="fl-toolbar">
        <h3>网关健康</h3>
        <div class="health-meta">
          <el-tag :type="statusTag">{{ statusText }}</el-tag>
          <span class="health-latency">{{ latency != null ? `${latency} ms` : '-' }}</span>
          <span v-if="checkedAt" class="health-time">检测于 {{ checkedAt }}</span>
          <el-button size="small" :loading="healthLoading" @click="checkHealth">重新检测</el-button>
        </div>
      </div>
      <el-alert
        v-if="healthError"
        type="error"
        :closable="false"
        show-icon
        :title="`网关不可达：${healthError}`"
      />
    </div>

    <div class="fl-card">
      <div class="fl-toolbar">
        <h3>路由</h3>
        <span class="hint">仅已发布且启用的路由进入网关；编辑只改草稿，不影响线上流量。</span>
      </div>
      <el-table v-loading="loading" :data="routes" border stripe>
        <el-table-column prop="route_id" label="路由 ID" min-width="180" />
        <el-table-column prop="uri" label="目标地址（草稿）" min-width="200" />
        <el-table-column label="谓词" min-width="240">
          <template #default="{ row }">{{ predicateSummary(row) }}</template>
        </el-table-column>
        <el-table-column prop="sort_order" label="排序" width="80" />
        <el-table-column label="状态" width="170">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'">
              {{ row.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </el-tag>
            <el-tag v-if="row.dirty" type="warning" style="margin-left: 6px">未发布</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发布版本" width="100">
          <template #default="{ row }">{{ row.published_version ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="启用" width="80">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '是' : '否' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="canWrite" label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEditRoute(row)">编辑</el-button>
            <el-button link type="success" :disabled="!row.dirty" @click="publishRoute(row)">发布</el-button>
            <el-button
              link
              type="warning"
              :disabled="row.published_version == null || row.published_version < 2"
              @click="rollbackRoute(row)"
            >
              回滚
            </el-button>
            <el-button link type="danger" @click="removeRoute(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !routes.length" description="暂无路由，新建后发布即可生效" :image-size="60" />
    </div>

    <div class="fl-card">
      <div class="fl-toolbar">
        <h3>灰度与限流规则</h3>
        <el-button v-if="canWrite" type="primary" plain @click="openCreateRule">新建规则</el-button>
      </div>
      <el-table v-loading="loading" :data="rules" border stripe>
        <el-table-column label="类型" width="110">
          <template #default="{ row }">
            <el-tag :type="row.rule_type === 'GRAY' ? 'warning' : 'danger'">
              {{ row.rule_type === 'GRAY' ? '灰度' : '限流' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="匹配" min-width="360">
          <template #default="{ row }">{{ ruleSummary(row) }}</template>
        </el-table-column>
        <el-table-column label="启用" width="80">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '是' : '否' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="canWrite" label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEditRule(row)">编辑</el-button>
            <el-button link type="danger" @click="removeRule(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !rules.length" description="暂无规则，可创建灰度分流或路径限流" :image-size="60" />
    </div>

    <el-dialog v-model="routeVisible" :title="routeEditing ? '编辑路由草稿' : '新建路由草稿'" width="640px">
      <el-alert v-if="routeError" type="error" :closable="false" :title="routeError" style="margin-bottom: 12px" />
      <el-form label-width="110px">
        <el-form-item label="路由 ID" required>
          <el-input v-model="routeForm.route_id" :disabled="!!routeEditing" placeholder="如 fenglin-collab-service" />
        </el-form-item>
        <el-form-item label="目标地址" required>
          <el-input v-model="routeForm.uri" placeholder="如 http://localhost:18096 或 ws://localhost:18120" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="routeForm.sort_order" :min="-1000" :max="1000" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="routeForm.enabled" />
        </el-form-item>
        <el-form-item label="谓词 JSON">
          <el-input v-model="routeForm.predicates" type="textarea" :rows="5" placeholder='[{"name":"Path","args":{"pattern":"/api/**"}}]' />
        </el-form-item>
        <el-form-item label="过滤器 JSON">
          <el-input v-model="routeForm.filters" type="textarea" :rows="3" placeholder="[]" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="routeVisible = false">取消</el-button>
        <el-button type="primary" :loading="routeSubmitting" @click="submitRoute">保存草稿</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="ruleVisible" :title="ruleEditing ? '编辑规则' : '新建规则'" width="560px">
      <el-alert v-if="ruleError" type="error" :closable="false" :title="ruleError" style="margin-bottom: 12px" />
      <el-form label-width="110px">
        <el-form-item label="规则类型" required>
          <el-select v-model="ruleForm.rule_type" :disabled="!!ruleEditing">
            <el-option label="灰度分流" value="GRAY" />
            <el-option label="路径限流" value="RATE_LIMIT" />
          </el-select>
        </el-form-item>
        <template v-if="ruleForm.rule_type === 'GRAY'">
          <el-form-item label="路由 ID" required>
            <el-input v-model="ruleForm.route_id" placeholder="按前缀匹配，如 b1-echo-route" />
          </el-form-item>
          <el-form-item label="匹配请求头">
            <el-input v-model="ruleForm.match_header" placeholder="X-Gray-Tag" />
          </el-form-item>
          <el-form-item label="匹配值" required>
            <el-input v-model="ruleForm.match_value" placeholder="如 canary" />
          </el-form-item>
          <el-form-item label="目标地址" required>
            <el-input v-model="ruleForm.target_uri" placeholder="命中后改写为，如 http://localhost:19002" />
          </el-form-item>
        </template>
        <template v-else>
          <el-form-item label="路径前缀" required>
            <el-input v-model="ruleForm.match_path" placeholder="如 /api/collab/v1/docs/" />
          </el-form-item>
          <el-form-item label="方法">
            <el-input v-model="ruleForm.method" placeholder="留空表示不限，如 GET" />
          </el-form-item>
          <el-form-item label="QPS" required>
            <el-input-number v-model="ruleForm.qps" :min="1" :max="100000" />
          </el-form-item>
        </template>
        <el-form-item label="启用">
          <el-switch v-model="ruleForm.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleVisible = false">取消</el-button>
        <el-button type="primary" :loading="ruleSubmitting" @click="submitRule">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
h3 {
  margin: 0 0 12px;
  font-size: 14px;
}

.health-meta {
  display: flex;
  align-items: center;
  gap: 12px;
}

.health-latency,
.health-time,
.hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.fl-card + .fl-card {
  margin-top: 16px;
}
</style>
