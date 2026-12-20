<script setup>
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import LineageGraph from './LineageGraph.vue'
import { formatDateTime, formatPercent } from '../../format'

defineProps({
  metric: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['back', 'edit', 'retry'])

function statusTone(status) {
  if (status === 'ACTIVE' || status === 'CERTIFIED') {
    return 'is-ok'
  }
  if (status === 'DEPRECATED') {
    return 'is-danger'
  }
  return 'is-warn'
}

function statusLabel(status) {
  return {
    ACTIVE: '在用',
    CERTIFIED: '在用',
    DRAFT: '草稿',
    DEPRECATED: '已下线'
  }[status] || status
}
</script>

<template>
  <section class="bi-metric-detail">
    <StatusState v-if="loading && !metric" state="loading" title="正在加载指标口径…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="指标详情加载失败"
      :description="error"
      @retry="emit('retry')"
    />

    <template v-else-if="metric">
      <header class="bi-detail-head">
        <div class="bi-detail-title">
          <button class="bi-back" type="button" @click="emit('back')">← 返回指标目录</button>
          <div class="bi-detail-title-row">
            <h2>{{ metric.name }}</h2>
            <span class="bi-badge" :class="statusTone(metric.status)">{{ statusLabel(metric.status) }}</span>
            <span class="bi-badge is-quiet">{{ metric.type === 'DERIVED' ? '派生指标' : '原子指标' }}</span>
          </div>
          <p class="bi-muted">{{ metric.english }} · {{ metric.definition }}</p>
          <div class="bi-detail-meta">
            <span class="bi-num">{{ metric.code }}</span>
            <span>负责人 {{ metric.owner }} · {{ metric.ownerDept }}</span>
            <span>当前版本 {{ metric.version }}</span>
            <span>更新 {{ formatDateTime(metric.updatedAt) }}</span>
          </div>
        </div>
        <div class="bi-detail-actions">
          <button
            v-if="actions.edit?.visible"
            class="bi-btn primary"
            type="button"
            :disabled="!actions.edit.allowed"
            :title="actions.edit.allowed ? '登记新的指标版本' : actions.edit.reason"
            @click="emit('edit')"
          >
            登记新版本
          </button>
        </div>
      </header>

      <PermissionNote
        :notes="permissionNotes"
        title="指标维护受限"
        description="指标版本与负责人维护入口已按权限隐藏："
      />

      <div class="bi-metric-grid">
        <article class="bi-panel bi-metric-card">
          <header class="bi-panel-head">
            <div>
              <h3>指标口径</h3>
              <p>业务定义与统计范围</p>
            </div>
          </header>
          <dl class="bi-definition">
            <dt>业务定义</dt>
            <dd>{{ metric.definition }}</dd>
            <dt>统计口径</dt>
            <dd>{{ metric.caliber }}</dd>
            <dt>计算逻辑</dt>
            <dd><code class="bi-code-block">{{ metric.formula }}</code></dd>
          </dl>
        </article>

        <article class="bi-panel bi-metric-card">
          <header class="bi-panel-head">
            <div>
              <h3>治理信息</h3>
              <p>负责人、质量与更新频率</p>
            </div>
          </header>
          <div class="bi-governance">
            <div>
              <span>业务负责人</span>
              <strong>{{ metric.owner }}</strong>
              <em>{{ metric.ownerDept }}</em>
            </div>
            <div>
              <span>数据管家</span>
              <strong>{{ metric.steward }}</strong>
              <em>指标治理组</em>
            </div>
            <div>
              <span>质量分</span>
              <strong class="bi-num">{{ formatPercent(metric.qualityScore) }}</strong>
              <em>规则校验通过率</em>
            </div>
            <div>
              <span>更新频率</span>
              <strong>{{ metric.freshness }}</strong>
              <em>数据时效 SLA</em>
            </div>
          </div>
          <div class="bi-tag-row">
            <span v-for="tag in metric.tags" :key="tag" class="bi-tag">{{ tag }}</span>
          </div>
          <div class="bi-source-list">
            <span>来源表</span>
            <code v-for="table in metric.sourceTables" :key="table">{{ table }}</code>
          </div>
          <div class="bi-source-list">
            <span>分析维度</span>
            <span v-for="dimension in metric.dimensions" :key="dimension" class="bi-tag is-strong">{{ dimension }}</span>
          </div>
        </article>

        <article class="bi-panel bi-metric-card is-wide">
          <header class="bi-panel-head">
            <div>
              <h3>指标血缘</h3>
              <p>从上游数据资产到下游驾驶舱与报表的加工链路</p>
            </div>
          </header>
          <LineageGraph
            :upstream="metric.lineage?.upstream || []"
            :downstream="metric.lineage?.downstream || []"
            :metric="metric"
          />
        </article>

        <article class="bi-panel bi-metric-card">
          <header class="bi-panel-head">
            <div>
              <h3>版本记录</h3>
              <p>口径变更与审批轨迹</p>
            </div>
            <span class="bi-badge is-quiet">{{ metric.versions?.length || 0 }} 个版本</span>
          </header>
          <ol class="bi-version-list">
            <li v-for="version in metric.versions" :key="version.version" :class="{ 'is-current': version.status === 'CURRENT' }">
              <div class="bi-version-head">
                <strong class="bi-num">{{ version.version }}</strong>
                <span class="bi-badge" :class="version.status === 'CURRENT' ? 'is-ok' : 'is-quiet'">
                  {{ version.status === 'CURRENT' ? '当前版本' : '历史版本' }}
                </span>
                <span class="bi-muted bi-num">{{ version.date }}</span>
              </div>
              <p>{{ version.change }}</p>
              <span class="bi-muted">变更人 {{ version.author }}</span>
            </li>
          </ol>
        </article>

        <article class="bi-panel bi-metric-card">
          <header class="bi-panel-head">
            <div>
              <h3>相关指标</h3>
              <p>同一主题域下关联分析</p>
            </div>
          </header>
          <ul class="bi-related-list">
            <li v-for="item in metric.related" :key="item">
              <code>{{ item }}</code>
              <span>关联指标</span>
            </li>
          </ul>
        </article>
      </div>
    </template>
  </section>
</template>
