<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { MOM_PERMISSIONS } from '../../constants'
import { equipmentActionStates, missingPermissionNotes } from '../../permissions'
import { integer, money, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, lowStock: 0, stockValue: 0, issuedQty: 0 })
const issues = reactive({ loading: true, error: '', items: [] })
const assets = reactive({ items: [] })
const filters = reactive({ keyword: '' })
const issuing = ref(null)
const busy = ref(false)
const formError = ref('')
const form = reactive({ qty: 1, equipmentCode: '', repairNo: '', applicant: '' })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.EQUIPMENT_WRITE]))
const issueAction = computed(() =>
  equipmentActionStates({}, { permissionSet: props.permissionSet }).issueSpare)

async function loadParts() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.spareParts({ keyword: filters.keyword.trim() })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '备件库存加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function loadIssues() {
  issues.loading = true
  issues.error = ''
  try {
    const data = await client.value.spareIssues()
    issues.items = data.items || []
  } catch (error) {
    issues.error = error.message || '领用记录加载失败'
    issues.items = []
  } finally {
    issues.loading = false
  }
}

async function loadAssets() {
  try {
    const data = await client.value.equipmentAssets({})
    assets.items = data.items || []
  } catch {
    assets.items = []
  }
}

function openIssue(row) {
  if (!issueAction.value.visible) {
    showToast(issueAction.value.reason || '缺少备件领用权限')
    return
  }
  if (row.stock <= 0) {
    showToast(`${row.name} 库存为 0，请先补货`)
    return
  }
  issuing.value = row
  form.qty = 1
  form.equipmentCode = assets.items[0]?.code || ''
  form.repairNo = ''
  form.applicant = ''
  formError.value = ''
}

async function submitIssue() {
  const qty = Number(form.qty || 0)
  if (!(qty > 0)) {
    formError.value = '领用数量必须大于 0'
    return
  }
  if (qty > issuing.value.stock) {
    formError.value = `库存不足，当前可用 ${issuing.value.stock} ${issuing.value.unit}`
    return
  }
  busy.value = true
  try {
    await client.value.issueSpare({
      partNo: issuing.value.partNo,
      qty,
      equipmentCode: form.equipmentCode,
      repairNo: form.repairNo,
      applicant: form.applicant
    })
    showToast(`${issuing.value.name} 已领用 ${qty} ${issuing.value.unit}`)
    issuing.value = null
    await Promise.all([loadParts(), loadIssues()])
  } catch (error) {
    formError.value = error.message || '领用失败'
  } finally {
    busy.value = false
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(loadParts, 280)
}

onMounted(() => {
  loadParts()
  loadIssues()
  loadAssets()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索备件</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索备件编号、名称、规格或库位" @input="onKeywordInput" />
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="loadParts">刷新库存</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>备件品种</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>关键备件与易损件</em>
      </div>
      <div class="mom-metric">
        <span>低于安全库存</span>
        <strong :class="summary.lowStock ? 'is-danger' : 'is-ok'">{{ integer(summary.lowStock) }}</strong>
        <em>需触发补货申请</em>
      </div>
      <div class="mom-metric">
        <span>库存金额</span>
        <strong>{{ money(summary.stockValue) }}</strong>
        <em>按移动加权平均价估算</em>
      </div>
      <div class="mom-metric">
        <span>累计领用</span>
        <strong>{{ integer(summary.issuedQty) }}</strong>
        <em>关联维修工单与设备</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载备件库存…" />
    <StatusState v-else-if="state.error" state="error" title="备件库存加载失败" :description="state.error" @retry="loadParts" />
    <StatusState v-else-if="!state.items.length" state="empty" title="没有匹配的备件" description="调整关键词，或先在设备主数据中维护备件。" />

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>备件编号</th>
              <th>名称 / 规格</th>
              <th>库位</th>
              <th>库存</th>
              <th>安全库存</th>
              <th class="mom-hide-md">单价</th>
              <th class="mom-hide-sm">最近领用</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.partNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.name }}</span>
                  <span class="mom-cell-sub">{{ row.spec }}</span>
                </div>
              </td>
              <td><code class="mom-cell-no">{{ row.location }}</code></td>
              <td class="mom-num">
                <span :class="row.stock < row.safetyStock ? 'mom-danger-text' : 'mom-strong'">
                  {{ integer(row.stock) }}
                </span>
                {{ row.unit }}
              </td>
              <td class="mom-num mom-muted">{{ integer(row.safetyStock) }}</td>
              <td class="mom-hide-md mom-num">{{ money(row.unitPrice) }}</td>
              <td class="mom-hide-sm mom-muted">{{ timeText(row.lastIssuedAt) }}</td>
              <td>
                <span class="mom-badge" :class="row.stock < row.safetyStock ? 'danger' : 'ok'">
                  {{ row.stock < row.safetyStock ? '低于安全库存' : '库存正常' }}
                </span>
              </td>
              <td class="mom-col-actions">
                <button
                  v-if="issueAction.visible"
                  class="mom-link"
                  type="button"
                  :disabled="row.stock <= 0"
                  @click="openIssue(row)"
                >
                  领用
                </button>
                <span v-else class="mom-muted">只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>红色库存表示低于安全库存，建议触发补货；领用会扣减库存并写入设备维修成本</span>
        <span class="mom-muted">领用动作需 <code>mom:equipment:write</code></span>
      </div>
    </div>

    <div class="mom-card">
      <div class="mom-panel-head">
        <h3>最近领用记录</h3>
        <span class="mom-muted" style="font-size: 10.5px;">关联设备与维修工单</span>
      </div>
      <StatusState v-if="issues.loading" title="正在加载领用记录…" />
      <StatusState v-else-if="issues.error" state="error" title="领用记录加载失败" :description="issues.error" @retry="loadIssues" />
      <StatusState v-else-if="!issues.items.length" state="empty" title="暂无领用记录" />
      <div v-else class="mom-table-wrap">
        <table class="mom-table mom-table-compact">
          <thead>
            <tr>
              <th>领用单</th>
              <th>备件</th>
              <th>数量</th>
              <th>设备</th>
              <th class="mom-hide-md">维修单</th>
              <th>领用人</th>
              <th class="mom-hide-sm">领用时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in issues.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.issueNo }}</code></td>
              <td>{{ row.partName }}</td>
              <td class="mom-num">{{ integer(row.qty) }}</td>
              <td><code class="mom-cell-no">{{ row.equipmentCode }}</code></td>
              <td class="mom-hide-md mom-muted">{{ row.repairNo || '—' }}</td>
              <td>{{ row.applicant }}</td>
              <td class="mom-hide-sm mom-muted">{{ timeText(row.issuedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="备件领用入口已按权限收起"
      description="当前角色可查看备件库存与领用记录；领用动作需要以下授权："
    />

    <ModalShell
      v-if="issuing"
      title="备件领用"
      :subtitle="`${issuing.partNo} · ${issuing.name} · 库存 ${issuing.stock} ${issuing.unit}`"
      width="540px"
      @close="issuing = null"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>领用数量</span>
          <input v-model="form.qty" type="number" min="1" :max="issuing.stock" />
        </label>
        <label class="mom-field">
          <span>用于设备</span>
          <select v-model="form.equipmentCode" aria-label="领用设备">
            <option value="">不指定</option>
            <option v-for="item in assets.items" :key="item.code" :value="item.code">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>关联维修单</span>
          <input v-model="form.repairNo" type="text" placeholder="如 RO-20261218-01" />
        </label>
        <label class="mom-field">
          <span>领用人</span>
          <input v-model="form.applicant" type="text" placeholder="默认当前用户" />
        </label>
      </div>
      <p class="mom-form-hint">领用后库存实时扣减；若低于安全库存，列表会标记并提示补货。</p>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="issuing = null">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submitIssue">
          {{ busy ? '提交中…' : '确认领用' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
