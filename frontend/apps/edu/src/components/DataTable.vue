<script setup>
defineProps({
  columns: { type: Array, default: () => [] },
  rows: { type: Array, default: () => [] },
  rowKey: { type: String, default: 'id' },
  loading: { type: Boolean, default: false },
  emptyText: { type: String, default: '暂无符合条件的记录' },
  emptyHint: { type: String, default: '调整筛选条件后重试，或确认当前学期与校区数据范围。' },
  clickable: { type: Boolean, default: false },
  selectedKey: { type: [String, Number], default: '' },
  dense: { type: Boolean, default: false }
})

const emit = defineEmits(['row-click'])
</script>

<template>
  <div class="edu-table-wrap" :class="{ 'is-dense': dense }">
    <table class="edu-table">
      <thead>
        <tr>
          <th
            v-for="column in columns"
            :key="column.key"
            :style="{ width: column.width || 'auto', textAlign: column.align || 'left' }"
            :class="{ 'is-mono': column.mono }"
          >
            {{ column.label }}
          </th>
        </tr>
      </thead>
      <tbody v-if="loading">
        <tr v-for="index in 4" :key="`skeleton-${index}`" class="is-skeleton">
          <td v-for="column in columns" :key="column.key">
            <span class="edu-skeleton"></span>
          </td>
        </tr>
      </tbody>
      <tbody v-else-if="rows.length">
        <tr
          v-for="(row, index) in rows"
          :key="row[rowKey] ?? index"
          :class="{
            'is-clickable': clickable,
            'is-selected': selectedKey !== '' && row[rowKey] === selectedKey
          }"
          @click="clickable && emit('row-click', row)"
        >
          <td
            v-for="column in columns"
            :key="column.key"
            :style="{ textAlign: column.align || 'left' }"
            :class="{ 'is-mono': column.mono, [`is-${column.tone || ''}`]: column.tone }"
          >
            <slot :name="`cell-${column.key}`" :row="row" :value="row[column.key]" :index="index">
              {{ row[column.key] ?? '—' }}
            </slot>
          </td>
        </tr>
      </tbody>
    </table>
    <div v-if="!loading && !rows.length" class="edu-empty">
      <span class="edu-empty-mark" aria-hidden="true">空</span>
      <div>
        <strong>{{ emptyText }}</strong>
        <p>{{ emptyHint }}</p>
      </div>
    </div>
  </div>
</template>
