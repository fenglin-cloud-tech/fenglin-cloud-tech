<script setup>
defineProps({
  upstream: { type: Array, default: () => [] },
  downstream: { type: Array, default: () => [] },
  metric: { type: Object, default: null }
})

const TYPE_LABELS = {
  TABLE: '数据表',
  VIEW: '视图',
  API: '接口',
  FILE: '文件',
  DASHBOARD: '驾驶舱',
  REPORT: '报表',
  METRIC: '指标'
}
</script>

<template>
  <div class="bi-lineage" role="img" aria-label="指标血缘关系图">
    <div class="bi-lineage-col">
      <h4>上游资产</h4>
      <div v-for="node in upstream" :key="node.id" class="bi-lineage-node is-upstream">
        <span class="bi-lineage-type">{{ TYPE_LABELS[node.type] || node.type }}</span>
        <strong>{{ node.name }}</strong>
        <em>{{ node.domain }}</em>
      </div>
      <p v-if="!upstream.length" class="bi-muted">暂无上游资产</p>
    </div>

    <div class="bi-lineage-link" aria-hidden="true">
      <span></span>
      <i>加工</i>
    </div>

    <div class="bi-lineage-col is-center">
      <h4>当前指标</h4>
      <div class="bi-lineage-node is-metric">
        <span class="bi-lineage-type">METRIC</span>
        <strong>{{ metric?.name }}</strong>
        <em>{{ metric?.code }} · {{ metric?.version }}</em>
      </div>
      <ul class="bi-lineage-facts">
        <li>更新频率 {{ metric?.freshness }}</li>
        <li>质量分 {{ metric?.qualityScore }}</li>
      </ul>
    </div>

    <div class="bi-lineage-link" aria-hidden="true">
      <span></span>
      <i>消费</i>
    </div>

    <div class="bi-lineage-col">
      <h4>下游消费</h4>
      <div v-for="node in downstream" :key="node.id" class="bi-lineage-node is-downstream">
        <span class="bi-lineage-type">{{ TYPE_LABELS[node.type] || node.type }}</span>
        <strong>{{ node.name }}</strong>
        <em>{{ node.domain }}</em>
      </div>
      <p v-if="!downstream.length" class="bi-muted">暂无下游消费</p>
    </div>
  </div>
</template>
