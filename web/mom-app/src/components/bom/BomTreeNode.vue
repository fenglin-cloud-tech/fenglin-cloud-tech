<script setup>
import { computed } from 'vue'
import { decimal, percentPoint } from '../../format'

const props = defineProps({
  node: { type: Object, required: true },
  expanded: { type: Object, required: true },
  toggle: { type: Function, required: true },
  depth: { type: Number, default: 1 }
})

const hasChildren = computed(() => Boolean(props.node.children?.length))
const isOpen = computed(() => props.expanded.has(props.node.id))
const lossQty = computed(() => Number(props.node.qty || 0) * Number(props.node.scrapRate || 0) / 100)
</script>

<template>
  <div class="mom-tree-node" data-testid="bom-tree-node">
    <div class="mom-tree-row" :style="{ paddingLeft: `${(depth - 1) * 22 + 10}px` }">
      <button
        v-if="hasChildren"
        class="mom-tree-toggle"
        type="button"
        :aria-expanded="isOpen"
        :aria-label="isOpen ? '收起子项' : '展开子项'"
        @click="toggle(node.id)"
      >
        {{ isOpen ? '−' : '+' }}
      </button>
      <span v-else class="mom-tree-dot" aria-hidden="true"></span>
      <span class="mom-tree-seq">{{ node.seq }}</span>
      <span class="mom-tree-main">
        <code class="mom-cell-no">{{ node.materialCode }}</code>
        <span class="mom-cell-sub">{{ node.materialName }}</span>
        <span v-if="node.spec" class="mom-tree-spec">{{ node.spec }}</span>
      </span>
      <span class="mom-tree-qty">
        <b>{{ decimal(node.qty, 3) }}</b>
        <em>{{ node.unit }}</em>
      </span>
      <span class="mom-tree-loss" :class="{ 'is-warn': node.scrapRate >= 2 }">
        {{ percentPoint(node.scrapRate) }}
        <em>损耗 {{ decimal(lossQty, 3) }}</em>
      </span>
      <span class="mom-tree-sub">
        <template v-if="node.substitutes?.length">
          <span
            v-for="sub in node.substitutes"
            :key="sub.materialCode"
            class="mom-sub-chip"
            :title="`${sub.materialName} · 优先级 ${sub.priority} · ${sub.remark}`"
          >
            {{ sub.materialCode }}
          </span>
        </template>
        <span v-else class="mom-muted">—</span>
      </span>
    </div>

    <div v-if="hasChildren && isOpen" class="mom-tree-children">
      <BomTreeNode
        v-for="child in node.children"
        :key="child.id"
        :node="child"
        :expanded="expanded"
        :toggle="toggle"
        :depth="depth + 1"
      />
    </div>
  </div>
</template>
