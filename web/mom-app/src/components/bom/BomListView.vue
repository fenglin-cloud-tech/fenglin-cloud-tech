<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { BOM_STATUSES, MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { dateText, decimal, integer, percentPoint } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['open', 'create-ecn'])

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({
  total: 0,
  released: 0,
  draft: 0,
  inactive: 0,
  substituteCount: 0,
  avgScrapRate: 0
})
const filters = reactive({ keyword: '', status: '' })
let searchTimer = null

const canWrite = computed(() => props.permissionSet.has(MOM_PERMISSIONS.BOM_WRITE))
const notes = computed(() => missingPermissionNotes(
  props.permissionSet,
  [MOM_PERMISSIONS.BOM_WRITE, MOM_PERMISSIONS.BOM_RELEASE]
))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.boms({
      keyword: filters.keyword.trim(),
      status: filters.status,
      page: 1,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || 'BOM 清单加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  load()
}

function openDetail(row) {
  emit('open', row.id)
}

function createEcn(row) {
  if (!canWrite.value) {
    showToast('缺少 BOM 维护权限 mom:bom:write，无法发起 ECN')
    return
  }
  emit('create-ecn', row)
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索 BOM</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="搜索 BOM 编号、名称、物料编码或负责人"
            @input="onKeywordInput"
          />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按 BOM 状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in BOM_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>BOM 总数</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>含多级结构 {{ summary.levelCount || '—' }} 层</em>
      </div>
      <div class="mom-metric">
        <span>已发布</span>
        <strong class="is-ok">{{ integer(summary.released) }}</strong>
        <em>可用于工单与 MRP 展开</em>
      </div>
      <div class="mom-metric">
        <span>草稿 / 停用</span>
        <strong>{{ integer(summary.draft) }} / {{ integer(summary.inactive) }}</strong>
        <em>草稿需发布后生效</em>
      </div>
      <div class="mom-metric">
        <span>替代料关系</span>
        <strong>{{ integer(summary.substituteCount) }}</strong>
        <em>平均损耗率 {{ percentPoint(summary.avgScrapRate) }}</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载 BOM 清单…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="BOM 清单加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的 BOM"
      description="调整关键词或状态筛选后重试；新 BOM 由工艺工程师在发布前维护。"
    >
      <template #action>
        <button class="mom-btn" type="button" @click="resetFilters">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>BOM 编码 / 名称</th>
              <th>成品物料</th>
              <th>版本</th>
              <th>状态</th>
              <th class="mom-hide-md">生效日期</th>
              <th class="mom-hide-md">结构</th>
              <th>替代料</th>
              <th>损耗率</th>
              <th class="mom-hide-sm">负责人</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id" class="mom-row-clickable" @click="openDetail(row)">
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.bomNo }}</code>
                  <span class="mom-cell-sub">{{ row.name }}</span>
                </div>
              </td>
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.materialCode }}</code>
                  <span class="mom-cell-sub">{{ row.spec }}</span>
                </div>
              </td>
              <td>
                <span class="mom-version">{{ row.version }}</span>
              </td>
              <td><StatusBadge kind="bom" :value="row.status" /></td>
              <td class="mom-hide-md mom-num">{{ dateText(row.effectDate) }}</td>
              <td class="mom-hide-md mom-num">{{ row.lineCount }} 行 / {{ row.levelCount }} 层</td>
              <td class="mom-num">{{ row.substituteCount }} 项</td>
              <td class="mom-num">{{ percentPoint(row.scrapRate) }}</td>
              <td class="mom-hide-sm">{{ row.owner }}</td>
              <td class="mom-col-actions" @click.stop>
                <button class="mom-link" type="button" @click="openDetail(row)">详情</button>
                <button
                  v-if="canWrite"
                  class="mom-link"
                  type="button"
                  :disabled="row.status === 'INACTIVE'"
                  :title="row.status === 'INACTIVE' ? '已停用 BOM 不可发起变更' : '基于该 BOM 发起 ECN'"
                  @click="createEcn(row)"
                >
                  发起 ECN
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 条 BOM，点击行查看版本、替代料与工艺路线</span>
        <span class="mom-muted">权限：<code>mom:bom:read</code> · 发布需 <code>mom:bom:release</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="BOM 维护与发布入口已按权限收起"
      description="当前角色可查看 BOM 清单、结构与工艺路线；以下动作需要额外授权："
    />

    <p class="mom-foot-note">
      用量损耗口径：单件标准用量 × (1 + 损耗率)；替代料按优先级展示，实际领料由 MRP 与工单按优先级匹配。
    </p>
  </section>
</template>
