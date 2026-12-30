<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import BomTreeNode from './BomTreeNode.vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { dateText, decimal } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true },
  initialBomId: { type: String, default: '' }
})

const { client } = inject('mom')

const boms = ref([])
const selectedId = ref(props.initialBomId || '')
const bom = ref(null)
const loading = ref(true)
const loadingBoms = ref(true)
const error = ref('')
const expanded = reactive(new Set())

const routeText = computed(() => {
  if (!bom.value?.route) {
    return '未维护工艺路线'
  }
  return `${bom.value.route.code} · ${bom.value.route.version}`
})

const lossTotal = computed(() => {
  if (!bom.value) {
    return 0
  }
  const walk = lines => lines.reduce((total, item) => total
    + Number(item.qty || 0) * Number(item.scrapRate || 0) / 100
    + (item.children?.length ? walk(item.children) : 0), 0)
  return walk(bom.value.lines || [])
})

function allIds(lines = [], result = []) {
  lines.forEach(item => {
    if (item.children?.length) {
      result.push(item.id)
      allIds(item.children, result)
    }
  })
  return result
}

function expandAll() {
  allIds(bom.value?.lines || []).forEach(id => expanded.add(id))
}

function collapseAll() {
  expanded.clear()
}

function toggle(id) {
  if (expanded.has(id)) {
    expanded.delete(id)
  } else {
    expanded.add(id)
  }
}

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

async function loadDetail() {
  if (!selectedId.value) {
    loading.value = false
    return
  }
  loading.value = true
  error.value = ''
  try {
    bom.value = await client.value.bom(selectedId.value)
    expanded.clear()
    expandAll()
  } catch (err) {
    error.value = err.message || 'BOM 结构加载失败'
    bom.value = null
  } finally {
    loading.value = false
  }
}

watch(selectedId, loadDetail)
watch(() => props.initialBomId, value => {
  if (value) {
    selectedId.value = value
  }
})

onMounted(async () => {
  await loadBoms()
  await loadDetail()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field">
          <span>选择 BOM</span>
          <select v-model="selectedId" aria-label="选择 BOM" :disabled="loadingBoms">
            <option v-for="item in boms" :key="item.id" :value="item.id">
              {{ item.bomNo }} · {{ item.name }}（{{ item.version }}）
            </option>
          </select>
        </label>
        <button class="mom-btn small" type="button" @click="expandAll">展开全部</button>
        <button class="mom-btn small" type="button" @click="collapseAll">收起全部</button>
      </div>
      <div v-if="bom" class="mom-toolbar-group mom-inline-meta">
        <StatusBadge kind="bom" :value="bom.status" />
        <span class="mom-version">{{ bom.version }}</span>
        <span class="mom-muted">生效 {{ dateText(bom.effectDate) }}</span>
      </div>
    </div>

    <div v-if="bom" class="mom-metric-grid">
      <div class="mom-metric">
        <span>结构层级</span>
        <strong>{{ bom.levelCount }} 层</strong>
        <em>{{ bom.name }}</em>
      </div>
      <div class="mom-metric">
        <span>物料行</span>
        <strong>{{ bom.lineCount }}</strong>
        <em>含子装配层级展开</em>
      </div>
      <div class="mom-metric">
        <span>替代料关系</span>
        <strong>{{ bom.substituteCount }}</strong>
        <em>按优先级与实际库存匹配</em>
      </div>
      <div class="mom-metric">
        <span>单层损耗量合计</span>
        <strong>{{ decimal(lossTotal, 3) }}</strong>
        <em>标准用量 × 损耗率</em>
      </div>
    </div>

    <StatusState v-if="loading" title="正在展开 BOM 多级结构…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="BOM 结构加载失败"
      :description="error"
      @retry="loadDetail"
    />
    <StatusState
      v-else-if="!bom"
      state="empty"
      title="暂无可展开的 BOM"
      description="请先在 BOM 清单中维护并发布版本。"
    />

    <div v-else class="mom-card">
      <div class="mom-tree-head">
        <span>物料 / 规格</span>
        <span>标准用量</span>
        <span>损耗</span>
        <span>替代料</span>
      </div>
      <div class="mom-tree">
        <BomTreeNode
          v-for="node in bom.lines"
          :key="node.id"
          :node="node"
          :expanded="expanded"
          :toggle="toggle"
          :depth="1"
        />
      </div>
      <div class="mom-table-foot">
        <span>工艺路线：{{ routeText }}</span>
        <span class="mom-muted">损耗率 ≥ 2% 的物料以琥珀色标记，需在 MRP 运算中计入净需求</span>
      </div>
    </div>

    <div v-if="bom?.ecns?.length" class="mom-card mom-panel">
      <div class="mom-panel-head">
        <h3>关联 ECN</h3>
        <span class="mom-muted">最近 {{ bom.ecns.length }} 条变更</span>
      </div>
      <div class="mom-ecn-mini">
        <div v-for="item in bom.ecns.slice(0, 4)" :key="item.id" class="mom-ecn-mini-row">
          <code class="mom-cell-no">{{ item.ecnNo }}</code>
          <span class="mom-ecn-mini-title">{{ item.title }}</span>
          <StatusBadge kind="ecn" :value="item.status" />
          <span class="mom-muted">{{ dateText(item.effectDate) }}</span>
        </div>
      </div>
    </div>

    <p class="mom-foot-note">
      多级结构按层级递归展开，用量为父级单件所需数量；替代料仅在主料缺料或 ECN 生效后启用。
    </p>
  </section>
</template>
