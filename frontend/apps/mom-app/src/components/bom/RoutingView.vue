<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, routingActionStates } from '../../permissions'
import { dateText, decimal, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true },
  initialBomId: { type: String, default: '' }
})

const { client, showToast } = inject('mom')

const boms = ref([])
const selectedId = ref(props.initialBomId || '')
const route = ref(null)
const loading = ref(true)
const loadingBoms = ref(true)
const error = ref('')
const missing = ref(false)
const releasing = ref(false)
const saving = ref(false)
const editing = ref(null)
const form = reactive({ setupMinutes: 0, runMinutes: 0, queueMinutes: 0, parametersText: '' })

const actions = computed(() => routingActionStates(route.value, { permissionSet: props.permissionSet }))
const notes = computed(() => missingPermissionNotes(
  props.permissionSet,
  [MOM_PERMISSIONS.BOM_WRITE, MOM_PERMISSIONS.BOM_RELEASE]
))

async function loadBoms() {
  loadingBoms.value = true
  try {
    const data = await client.value.boms({ page: 1, size: 100 })
    boms.value = data.items || []
    if (!boms.value.some(item => item.id === selectedId.value)) {
      selectedId.value = boms.value[0]?.id || ''
    }
  } catch (err) {
    error.value = err.message || 'BOM 清单加载失败'
  } finally {
    loadingBoms.value = false
  }
}

async function loadRoute() {
  if (!selectedId.value) {
    loading.value = false
    return
  }
  loading.value = true
  error.value = ''
  missing.value = false
  try {
    route.value = await client.value.routing(selectedId.value)
  } catch (err) {
    route.value = null
    if (err.status === 404) {
      missing.value = true
    } else {
      error.value = err.message || '工艺路线加载失败'
    }
  } finally {
    loading.value = false
  }
}

function openEdit(operation) {
  if (!actions.value.edit.allowed) {
    showToast(actions.value.edit.reason || '缺少工艺维护权限')
    return
  }
  editing.value = operation
  form.setupMinutes = operation.setupMinutes
  form.runMinutes = operation.runMinutes
  form.queueMinutes = operation.queueMinutes
  form.parametersText = (operation.parameters || [])
    .map(item => `${item.name}=${item.value}`)
    .join('\n')
}

async function saveOperation() {
  if (!editing.value || saving.value) {
    return
  }
  saving.value = true
  try {
    const parameters = form.parametersText
      .split('\n')
      .map(line => line.split('='))
      .filter(parts => parts[0]?.trim())
      .map(parts => ({ name: parts[0].trim(), value: (parts[1] || '').trim() }))
    route.value = await client.value.updateOperation(route.value.bomId || selectedId.value, editing.value.id, {
      setupMinutes: Number(form.setupMinutes),
      runMinutes: Number(form.runMinutes),
      queueMinutes: Number(form.queueMinutes),
      parameters
    })
    showToast(`工序 ${editing.value.seq} ${editing.value.name} 参数已保存`)
    editing.value = null
  } catch (err) {
    showToast(err.message || '工序参数保存失败')
  } finally {
    saving.value = false
  }
}

async function releaseRoute() {
  if (!actions.value.release.allowed || releasing.value) {
    return
  }
  releasing.value = true
  try {
    route.value = await client.value.releaseRoute(route.value.bomId || selectedId.value)
    showToast(`工艺路线 ${route.value.code} ${route.value.version} 已发布`)
  } catch (err) {
    showToast(err.message || '工艺路线发布失败')
  } finally {
    releasing.value = false
  }
}

watch(selectedId, loadRoute)
watch(() => props.initialBomId, value => {
  if (value) {
    selectedId.value = value
  }
})

onMounted(async () => {
  await loadBoms()
  await loadRoute()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field">
          <span>选择 BOM</span>
          <select v-model="selectedId" aria-label="选择工艺路线所属 BOM" :disabled="loadingBoms">
            <option v-for="item in boms" :key="item.id" :value="item.id">
              {{ item.bomNo }} · {{ item.name }}
            </option>
          </select>
        </label>
      </div>
      <div v-if="route" class="mom-toolbar-group">
        <StatusBadge kind="route" :value="route.status" />
        <span class="mom-version">{{ route.version }}</span>
        <button
          v-if="actions.release.visible"
          class="mom-btn small primary"
          type="button"
          :disabled="!actions.release.allowed || releasing"
          :title="actions.release.allowed ? '发布当前草稿工艺路线' : actions.release.reason"
          @click="releaseRoute"
        >
          {{ releasing ? '发布中…' : '发布工艺路线' }}
        </button>
        <button class="mom-btn small" type="button" @click="loadRoute">刷新</button>
      </div>
    </div>

    <StatusState v-if="loading" title="正在加载工艺路线与工序参数…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="工艺路线加载失败"
      :description="error"
      @retry="loadRoute"
    />
    <StatusState
      v-else-if="missing || !route"
      state="empty"
      title="该 BOM 尚未维护工艺路线"
      description="工艺路线由工艺工程师维护，发布后才能用于工时测算与 APS 排程。"
    />

    <template v-else>
      <div class="mom-route-head mom-card">
        <div>
          <div class="mom-inline-meta">
            <code class="mom-cell-no">{{ route.code }}</code>
            <StatusBadge kind="route" :value="route.status" />
            <span class="mom-version">{{ route.version }}</span>
          </div>
          <h2>{{ route.name }}</h2>
          <p class="mom-muted">{{ route.description }}</p>
        </div>
        <div class="mom-route-meta">
          <div><span>生效日期</span><strong>{{ dateText(route.effectDate) }}</strong></div>
          <div><span>负责人</span><strong>{{ route.owner }}</strong></div>
        </div>
      </div>

      <div class="mom-metric-grid">
        <div class="mom-metric">
          <span>工序数</span>
          <strong>{{ integer(route.operationCount) }} 道</strong>
          <em>含准备、单件与排队工时</em>
        </div>
        <div class="mom-metric">
          <span>准备工时合计</span>
          <strong>{{ decimal(route.totalSetupMinutes, 0) }} min</strong>
          <em>按每批一次计</em>
        </div>
        <div class="mom-metric">
          <span>单件工时合计</span>
          <strong>{{ decimal(route.totalRunMinutes, 1) }} min</strong>
          <em>含老化 24h 工序</em>
        </div>
        <div class="mom-metric">
          <span>工艺参数</span>
          <strong>{{ integer(route.parameterCount) }} 项</strong>
          <em>温度、链速、扭矩等关键控制点</em>
        </div>
      </div>

      <div class="mom-card">
        <div class="mom-panel-head">
          <h3>工序与参数</h3>
          <span class="mom-muted">参数修改需 <code>mom:bom:write</code>，发布需 <code>mom:bom:release</code></span>
        </div>
        <div class="mom-table-wrap">
          <table class="mom-table">
            <thead>
              <tr>
                <th>工序号</th>
                <th>工序名称</th>
                <th>工作中心</th>
                <th>准备工时</th>
                <th>单件工时</th>
                <th>排队工时</th>
                <th>工艺参数</th>
                <th class="mom-col-actions">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="operation in route.operations" :key="operation.id">
                <td class="mom-num">{{ operation.seq }}</td>
                <td>
                  <div class="mom-cell-title">
                    <span>{{ operation.name }}</span>
                    <span class="mom-cell-sub">{{ operation.description }}</span>
                  </div>
                </td>
                <td>
                  <div class="mom-cell-title">
                    <code class="mom-cell-no">{{ operation.workCenter }}</code>
                    <span class="mom-cell-sub">{{ operation.workCenterName }}</span>
                  </div>
                </td>
                <td class="mom-num">{{ decimal(operation.setupMinutes, 1) }} min</td>
                <td class="mom-num">{{ decimal(operation.runMinutes, 1) }} min</td>
                <td class="mom-num">{{ decimal(operation.queueMinutes, 1) }} min</td>
                <td>
                  <div class="mom-param-list">
                    <span v-for="param in operation.parameters" :key="param.name" class="mom-param-chip">
                      {{ param.name }} <b>{{ param.value }}</b>
                    </span>
                  </div>
                </td>
                <td class="mom-col-actions">
                  <button
                    v-if="actions.edit.visible"
                    class="mom-link"
                    type="button"
                    :disabled="!actions.edit.allowed"
                    :title="actions.edit.allowed ? '编辑工序工时与参数' : actions.edit.reason"
                    @click="openEdit(operation)"
                  >
                    编辑参数
                  </button>
                  <span v-else class="mom-muted">只读</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="mom-table-foot">
          <span>工序参数直接决定 APS 节拍与产能负荷，修改后需重新排程</span>
          <span class="mom-muted">{{ route.operations.length }} 道工序 · {{ route.parameterCount }} 项参数</span>
        </div>
      </div>

      <PermissionNote
        :notes="notes"
        title="工艺维护与发布入口已按权限收起"
        description="当前角色可查看工艺路线与参数；以下动作需要额外授权："
      />
    </template>

    <ModalShell
      v-if="editing"
      title="编辑工序参数"
      :subtitle="`${editing.seq} · ${editing.name} · ${editing.workCenterName}`"
      width="560px"
      @close="editing = null"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>准备工时（min）</span>
          <input v-model.number="form.setupMinutes" type="number" min="0" step="0.5" />
        </label>
        <label class="mom-field">
          <span>单件工时（min）</span>
          <input v-model.number="form.runMinutes" type="number" min="0" step="0.1" />
        </label>
        <label class="mom-field">
          <span>排队工时（min）</span>
          <input v-model.number="form.queueMinutes" type="number" min="0" step="0.5" />
        </label>
        <label class="mom-field mom-field-full">
          <span>工艺参数（每行一项，格式：名称=值）</span>
          <textarea v-model="form.parametersText" rows="5" placeholder="回流温度=245 ℃&#10;链速=0.8 m/min" />
        </label>
      </div>
      <template #footer>
        <button class="mom-btn" type="button" @click="editing = null">取消</button>
        <button class="mom-btn primary" type="button" :disabled="saving" @click="saveOperation">
          {{ saving ? '保存中…' : '保存参数' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
