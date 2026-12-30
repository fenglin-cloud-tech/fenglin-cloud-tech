<script setup>
import { computed } from 'vue'

const props = defineProps({
  node: { type: Object, required: true },
  selectedId: { type: String, default: '' },
  expandedIds: { type: Array, default: () => [] },
  depth: { type: Number, default: 0 }
})

const emit = defineEmits(['select', 'toggle'])

const expanded = computed(() => props.expandedIds.includes(props.node.id))
const hasChildren = computed(() => (props.node.children || []).length > 0)
const usage = computed(() => {
  if (!props.node.establishment) {
    return 0
  }
  return Math.min(100, Math.round((props.node.headcount / props.node.establishment) * 100))
})
</script>

<template>
  <li class="hcm-tree-node">
    <div
      class="hcm-tree-row"
      :class="{ active: selectedId === node.id, 'has-children': hasChildren }"
      :style="{ paddingLeft: `${10 + depth * 16}px` }"
      role="treeitem"
      :aria-expanded="hasChildren ? expanded : undefined"
      :aria-selected="selectedId === node.id"
      @click="emit('select', node.id)"
    >
      <button
        v-if="hasChildren"
        class="hcm-tree-toggle"
        type="button"
        :aria-label="`${expanded ? '收起' : '展开'}${node.name}`"
        @click.stop="emit('toggle', node.id)"
      >
        {{ expanded ? '−' : '+' }}
      </button>
      <span v-else class="hcm-tree-dot" aria-hidden="true"></span>
      <span class="hcm-tree-name">{{ node.name }}</span>
      <span class="hcm-tree-count" :title="`在职 ${node.headcount} 人 / 编制 ${node.establishment} 人`">
        {{ node.headcount }}/{{ node.establishment }}
      </span>
      <span class="hcm-tree-meter" aria-hidden="true">
        <span :style="{ width: `${usage}%` }"></span>
      </span>
    </div>
    <ul v-if="hasChildren && expanded" class="hcm-tree-children" role="group">
      <OrgTreeNode
        v-for="child in node.children"
        :key="child.id"
        :node="child"
        :selected-id="selectedId"
        :expanded-ids="expandedIds"
        :depth="depth + 1"
        @select="emit('select', $event)"
        @toggle="emit('toggle', $event)"
      />
    </ul>
  </li>
</template>
