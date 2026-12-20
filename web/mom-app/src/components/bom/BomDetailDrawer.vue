<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { MOM_PERMISSIONS } from '../../constants'
import { bomActionStates, missingPermissionNotes } from '../../permissions'
import { dateText, decimal, integer, percentPoint } from '../../format'

const props = defineProps({
  bomId: { type: String, required: true },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['close', 'go-routing', 'create-ecn'])

const { client, showToast } = inject('mom')

const bom = ref(null)
const loading = ref(true)
const error = ref('')
const releasing = ref(false)
const expanded = ref(true)

function flatten(lines = [], depth = 1, result = []) {
  lines.forEach(item => {
    result.push({ ...item, depth })
    if (item.children?.length) {
      flatten(item.children, depth + 1, result)
    }
  })
  return result
}

const flatLines = computed(() => flatten(bom.value?.lines || []))

const lossTotal = computed(() => flatLines.value.reduce(
  (total, item) => total + Number(item.qty || 0) * Number(item.scrapRate || 0) / 100,
  0
))

const actions = computed(() => bomActionStates(bom.value, { permissionSet: props.permissionSet }))
const notes = computed(() => missingPermissionNotes(
  props.permissionSet,
  [MOM_PERMISSIONS.BOM_WRITE, MOM_PERMISSIONS.BOM_RELEASE]
))

async function load() {
  loading.value = true
  error.value = ''
  try {
    bom.value = await client.value.bom(props.bomId)
  } catch (err) {
    error.value = err.message || 'BOM 详情加载失败'
    bom.value = null
  } finally {
    loading.value = false
  }
}

async function release() {
  if (!actions.value.release.allowed || releasing.value) {
    return
  }
  releasing.value = true
  try {
    bom.value = await client.value.releaseBom(bom.value.id)
    showToast(`BOM ${bom.value.bomNo} ${bom.value.version} 已发布生效`)
  } catch (err) {
    showToast(err.message || '发布失败，请稍后重试')
  } finally {
    releasing.value = false
  }
}

function createEcn() {
  if (!actions.value.ecn.visible) {
    return
  }
  emit('create-ecn', bom.value)
}

function onKeydown(event) {
  if (event.key === 'Escape') {
    emit('close')
  }
}

watch(() => props.bomId, load, { immediate: true })

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div class="mom-drawer-mask" @click.self="emit('close')">
    <aside class="mom-drawer" role="dialog" aria-modal="true" aria-label="BOM 详情">
      <header class="mom-drawer-head">
        <div v-if="bom" class="mom-drawer-title">
          <code class="mom-cell-no">{{ bom.bomNo }}</code>
          <h2>{{ bom.name }}</h2>
          <div class="mom-inline-meta">
            <StatusBadge kind="bom" :value="bom.status" />
            <span class="mom-version">{{ bom.version }}</span>
            <span class="mom-muted">{{ bom.plant }} · 生效 {{ dateText(bom.effectDate) }}</span>
          </div>
        </div>
        <div v-else class="mom-drawer-title">
          <h2>BOM 详情</h2>
        </div>
        <button class="mom-icon-btn" type="button" aria-label="关闭详情" @click="emit('close')">×</button>
      </header>

      <div class="mom-drawer-body">
        <StatusState v-if="loading" title="正在加载 BOM 详情…" />
        <StatusState
          v-else-if="error"
          state="error"
          title="BOM 详情加载失败"
          :description="error"
          @retry="load"
        />

        <template v-else-if="bom">
          <div class="mom-detail-actions">
            <button
              v-if="actions.release.visible"
              class="mom-btn primary"
              type="button"
              :disabled="!actions.release.allowed || releasing"
              :title="actions.release.allowed ? '发布当前草稿版本并生效' : actions.release.reason"
              @click="release"
            >
              {{ releasing ? '发布中…' : '发布当前版本' }}
            </button>
            <button
              v-if="actions.ecn.visible"
              class="mom-btn"
              type="button"
              :disabled="!actions.ecn.allowed"
              :title="actions.ecn.allowed ? '基于当前 BOM 发起 ECN' : actions.ecn.reason"
              @click="createEcn"
            >
              发起 ECN
            </button>
            <button class="mom-btn" type="button" @click="emit('go-routing', bom.id)">查看工艺路线</button>
          </div>

          <div class="mom-detail-grid">
            <div><span>成品物料</span><strong><code>{{ bom.materialCode }}</code></strong><em>{{ bom.spec }}</em></div>
            <div><span>版本 / 状态</span><strong>{{ bom.version }}</strong><em><StatusBadge kind="bom" :value="bom.status" /></em></div>
            <div><span>生效日期</span><strong>{{ dateText(bom.effectDate) }}</strong><em>{{ bom.expiryDate ? `失效 ${dateText(bom.expiryDate)}` : '长期有效' }}</em></div>
            <div><span>工厂 / 负责人</span><strong>{{ bom.plant }}</strong><em>{{ bom.owner }}</em></div>
            <div><span>结构层级</span><strong>{{ bom.levelCount }} 层 / {{ bom.lineCount }} 行</strong><em>{{ bom.substituteCount }} 项替代料</em></div>
            <div><span>成品率</span><strong>{{ percentPoint(bom.yieldRate) }}</strong><em>标准损耗 {{ percentPoint(bom.scrapRate) }}</em></div>
          </div>

          <p class="mom-detail-desc">{{ bom.description }}</p>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>版本与生效状态</h3>
              <span class="mom-muted">当前 {{ bom.version }} · 共 {{ bom.versions.length }} 个版本</span>
            </div>
            <div class="mom-version-list">
              <div
                v-for="version in bom.versions"
                :key="version.version"
                class="mom-version-item"
                :class="{ 'is-current': version.version === bom.version }"
              >
                <div class="mom-version-marker" aria-hidden="true"></div>
                <div class="mom-version-main">
                  <div class="mom-version-line">
                    <strong>{{ version.version }}</strong>
                    <StatusBadge kind="bom" :value="version.status" />
                    <span class="mom-muted">生效 {{ dateText(version.effectDate) }}</span>
                  </div>
                  <p>{{ version.note }}</p>
                  <span class="mom-muted">
                    {{ version.changeNo || '无关联 ECN' }} · 发布人 {{ version.releasedBy || '—' }}
                  </span>
                </div>
              </div>
            </div>
          </section>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>BOM 行、替代料与用量损耗</h3>
              <button class="mom-link" type="button" @click="expanded = !expanded">
                {{ expanded ? '收起子项' : '展开子项' }}
              </button>
            </div>
            <div class="mom-table-wrap">
              <table class="mom-table mom-table-compact">
                <thead>
                  <tr>
                    <th>层级 / 物料</th>
                    <th>规格</th>
                    <th>标准用量</th>
                    <th>损耗率</th>
                    <th>含损耗用量</th>
                    <th>替代料</th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="line in flatLines"
                    v-show="expanded || line.depth === 1"
                    :key="line.id"
                  >
                    <td>
                      <div class="mom-line-name" :style="{ paddingLeft: `${(line.depth - 1) * 16}px` }">
                        <span class="mom-tree-seq">{{ line.seq }}</span>
                        <code class="mom-cell-no">{{ line.materialCode }}</code>
                        <span class="mom-cell-sub">{{ line.materialName }}</span>
                      </div>
                    </td>
                    <td class="mom-muted">{{ line.spec }}</td>
                    <td class="mom-num">{{ decimal(line.qty, 3) }} {{ line.unit }}</td>
                    <td class="mom-num" :class="{ 'mom-warn-text': line.scrapRate >= 2 }">{{ percentPoint(line.scrapRate) }}</td>
                    <td class="mom-num">{{ decimal(Number(line.qty) * (1 + Number(line.scrapRate) / 100), 3) }} {{ line.unit }}</td>
                    <td>
                      <div v-if="line.substitutes?.length" class="mom-sub-list">
                        <span
                          v-for="sub in line.substitutes"
                          :key="sub.materialCode"
                          class="mom-sub-chip"
                          :title="`${sub.materialName} · 优先级 ${sub.priority} · ${sub.remark}`"
                        >
                          {{ sub.materialCode }}
                        </span>
                      </div>
                      <span v-else class="mom-muted">—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div class="mom-loss-strip">
              <span>标准用量合计以各层单件用量统计</span>
              <span>单层损耗量合计 <b>{{ decimal(lossTotal, 3) }}</b></span>
              <span>成品率 <b>{{ percentPoint(bom.yieldRate) }}</b></span>
            </div>
          </section>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>工艺路线摘要</h3>
              <span class="mom-muted">{{ bom.route ? `${bom.route.code} · ${bom.route.version}` : '未维护' }}</span>
            </div>
            <div v-if="bom.route" class="mom-route-summary">
              <div><span>路线名称</span><strong>{{ bom.route.name }}</strong></div>
              <div><span>状态</span><strong><StatusBadge kind="route" :value="bom.route.status" /></strong></div>
              <div><span>工序数</span><strong>{{ integer(bom.route.operationCount) }} 道</strong></div>
              <div><span>生效日期</span><strong>{{ dateText(bom.route.effectDate) }}</strong></div>
              <button class="mom-btn small" type="button" @click="emit('go-routing', bom.id)">查看工序参数</button>
            </div>
            <p v-else class="mom-muted">尚未维护工艺路线，发布后可下达工单。</p>
          </section>

          <section class="mom-detail-section">
            <div class="mom-section-head">
              <h3>关联 ECN 变更</h3>
              <span class="mom-muted">{{ bom.ecns.length }} 条</span>
            </div>
            <div v-if="bom.ecns.length" class="mom-ecn-mini">
              <div v-for="item in bom.ecns" :key="item.id" class="mom-ecn-mini-row">
                <code class="mom-cell-no">{{ item.ecnNo }}</code>
                <span class="mom-ecn-mini-title">{{ item.title }}</span>
                <StatusBadge kind="ecn" :value="item.status" />
                <span class="mom-muted">{{ dateText(item.effectDate) }}</span>
              </div>
            </div>
            <p v-else class="mom-muted">暂无变更记录。</p>
          </section>

          <PermissionNote
            :notes="notes"
            title="发布与变更入口已按权限收起"
            description="当前角色缺少以下权限，相关按钮已隐藏；只读查看不受影响："
          />
        </template>
      </div>
    </aside>
  </div>
</template>
