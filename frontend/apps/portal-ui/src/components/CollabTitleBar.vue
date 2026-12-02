<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import type * as Y from 'yjs'

/**
 * COL-07 二期遗留项：协同标题。
 * 标题存于同一 Y.Doc 的 Y.Text('title')，由 collab-rt 随正文一起写回；
 * 输入按前后缀 diff 写入，避免整串替换造成远端光标跳动。
 */
const props = defineProps<{
  doc?: Y.Doc | null
  readonly?: boolean
  maxlength?: number
}>()

const title = ref('')
const disabled = ref(true)
let ytext: Y.Text | null = null
let observer: (() => void) | null = null
let lastNonEmpty = ''

function detach() {
  if (ytext && observer) {
    ytext.unobserve(observer)
  }
  ytext = null
  observer = null
}

function attach() {
  detach()
  const doc = props.doc
  disabled.value = !doc
  if (!doc) {
    title.value = ''
    return
  }
  ytext = doc.getText('title')
  const sync = () => {
    title.value = ytext ? ytext.toString() : ''
    if (title.value.trim()) {
      lastNonEmpty = title.value
    }
  }
  observer = sync
  ytext.observe(sync)
  sync()
}

watch(() => props.doc, attach, { immediate: true })

function applyTitle(next: string) {
  if (!ytext) return
  const doc = ytext.doc
  if (!doc) return
  const prev = ytext.toString()
  if (prev === next) return
  let start = 0
  while (start < prev.length && start < next.length && prev[start] === next[start]) {
    start += 1
  }
  let endPrev = prev.length
  let endNext = next.length
  while (endPrev > start && endNext > start && prev[endPrev - 1] === next[endNext - 1]) {
    endPrev -= 1
    endNext -= 1
  }
  const removeCount = endPrev - start
  const insertText = next.slice(start, endNext)
  doc.transact(() => {
    if (removeCount > 0) ytext?.delete(start, removeCount)
    if (insertText) ytext?.insert(start, insertText)
  })
}

function onInput(value: string) {
  applyTitle(value)
}

function onBlur() {
  // 标题不允许为空：失焦时恢复最近一次非空标题，避免把空标题同步给其他会话。
  if (!title.value.trim() && lastNonEmpty) {
    applyTitle(lastNonEmpty)
  }
}

onBeforeUnmount(detach)
</script>

<template>
  <div class="collab-title">
    <el-input
      v-model="title"
      :readonly="readonly || disabled"
      :maxlength="maxlength ?? 128"
      placeholder="文档标题"
      @input="onInput"
      @blur="onBlur"
    />
    <span class="fl-muted">
      {{ readonly ? '标题只读' : disabled ? '标题加载中…' : '标题协同编辑，自动保存' }}
    </span>
  </div>
</template>

<style scoped>
.collab-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 10px 0 4px;
}
.collab-title :deep(.el-input) {
  flex: 1;
}
</style>
