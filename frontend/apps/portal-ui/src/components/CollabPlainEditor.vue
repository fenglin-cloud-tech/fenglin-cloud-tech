<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { Editor } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import Collaboration from '@tiptap/extension-collaboration'
import CollaborationCursor from '@tiptap/extension-collaboration-cursor'
import { HocuspocusProvider } from '@hocuspocus/provider'
import * as Y from 'yjs'
import { collabApi } from '@fenglin/api-client'
import { describeError } from '@/utils/error'
import CollabTitleBar from '@/components/CollabTitleBar.vue'

const props = defineProps<{
  docId: string
  tenantId: string
  userName?: string
}>()

const host = ref<HTMLElement | null>(null)
const editor = shallowRef<Editor | null>(null)
const provider = shallowRef<HocuspocusProvider | null>(null)
const ydocRef = shallowRef<Y.Doc | null>(null)
const status = ref<'connecting' | 'connected' | 'disconnected' | 'error'>('connecting')
const role = ref<'EDITOR' | 'VIEWER'>('VIEWER')
const reason = ref('')
const error = ref('')
const peerCount = ref(1)
type CollabPeer = { clientId: number; name: string; color: string }
const peers = ref<CollabPeer[]>([])
const CURSOR_COLORS = ['#f56c6c', '#e6a23c', '#67c23a', '#409eff', '#9b59b6', '#16a085']
const localUser = {
  name: props.userName || '协作者',
  color: CURSOR_COLORS[Math.floor(Math.random() * CURSOR_COLORS.length)],
}

const readonly = computed(() => role.value !== 'EDITOR')
const statusText = computed(() => {
  if (status.value === 'connected') return '实时协同已连接'
  if (status.value === 'connecting') return '正在连接实时协同…'
  if (status.value === 'error') return '实时协同不可用'
  return '实时协同已断开，正在重连…'
})
const reasonText = computed(() => {
  if (reason.value === 'RICH_FORMAT') return '富文本暂不支持协同写回，当前为只读'
  return readonly.value ? '当前为只读（VIEWER）' : '可编辑（EDITOR）'
})

let awarenessHandler: (() => void) | null = null

onMounted(async () => {
  try {
    const ticket = await collabApi.docs.rtTicket(props.docId, 'PORTAL')
    role.value = ticket.role
    reason.value = ticket.reason ?? ''
    const ydoc = new Y.Doc()
    ydocRef.value = ydoc
    const url = `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}/ws/collab/v1/rt`
    const p = new HocuspocusProvider({
      url,
      name: `${props.tenantId}_${props.docId}`,
      // 票据可续期：每次（重）连接都重新签发，断线超过 5 分钟也能自动恢复。
      token: () => collabApi.docs.rtTicket(props.docId, 'PORTAL').then((fresh) => fresh.ticket),
      document: ydoc,
      onStatus: ({ status: next }) => {
        status.value = next === 'connected' ? 'connected' : next === 'connecting' ? 'connecting' : 'disconnected'
      },
      onAuthenticationFailed: ({ reason: why }) => {
        status.value = 'error'
        error.value = `实时协同鉴权失败：${why}`
      },
    })
    provider.value = p
    p.setAwarenessField('user', localUser)

    const updatePeers = () => {
      const states = p.awareness?.getStates()
      if (!states) {
        peers.value = []
        peerCount.value = 1
        return
      }
      const list: CollabPeer[] = []
      states.forEach((state, clientId) => {
        const user = state?.user as { name?: string; color?: string } | undefined
        if (user) {
          list.push({ clientId, name: user.name || '协作者', color: user.color || '#909399' })
        }
      })
      peers.value = list
      peerCount.value = Math.max(list.length, 1)
    }
    if (p.awareness) {
      p.awareness.on('change', updatePeers)
      awarenessHandler = updatePeers
      updatePeers()
    }

    editor.value = new Editor({
      element: host.value as HTMLElement,
      editable: !ticket.readonly,
      extensions: [
        // 本轮只做纯文本最小闭环：关闭格式化与历史，避免落库为 PLAIN 后格式丢失。
        StarterKit.configure({
          bold: false,
          italic: false,
          strike: false,
          code: false,
          heading: false,
          bulletList: false,
          orderedList: false,
          listItem: false,
          blockquote: false,
          codeBlock: false,
          horizontalRule: false,
          hardBreak: false,
          history: false,
          dropcursor: false,
          gapcursor: false,
        }),
        Collaboration.configure({ document: ydoc }),
        CollaborationCursor.configure({ provider: p, user: localUser }),
      ],
      editorProps: {
        attributes: {
          class: 'collab-prosemirror',
          'aria-label': '协同编辑正文',
        },
      },
    })
  } catch (err) {
    status.value = 'error'
    error.value = describeError(err)
  }
})

onBeforeUnmount(() => {
  if (provider.value?.awareness && awarenessHandler) {
    provider.value.awareness.off('change', awarenessHandler)
  }
  editor.value?.destroy()
  provider.value?.destroy()
  editor.value = null
  provider.value = null
  ydocRef.value = null
})
</script>

<template>
  <div class="collab-shell">
    <div class="collab-bar">
      <span class="collab-dot" :class="`is-${status}`"></span>
      <span class="collab-status">{{ statusText }}</span>
      <el-tag size="small" :type="readonly ? 'info' : 'success'">{{ readonly ? 'VIEWER' : 'EDITOR' }}</el-tag>
      <span class="fl-muted">{{ reasonText }}</span>
      <span class="fl-muted">在线 {{ peerCount }} 人</span>
      <span v-if="peers.length" class="collab-peers">
        <span v-for="peer in peers" :key="peer.clientId" class="collab-peer">
          <i class="collab-peer__dot" :style="{ background: peer.color }"></i>{{ peer.name }}
        </span>
      </span>
      <span class="fl-muted">自动保存（防抖约 1 秒）</span>
    </div>
    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 8px" />
    <CollabTitleBar :doc="ydocRef" :readonly="readonly" />
    <div ref="host" class="collab-editor"></div>
  </div>
</template>

<style scoped>
.collab-shell {
  margin-top: 12px;
}
.collab-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 10px;
  margin-bottom: 8px;
  border: 1px solid var(--fl-color-border-light, #ebeef5);
  border-radius: 4px;
  background: var(--fl-color-fill-light, #fafafa);
  font-size: 12px;
}
.collab-status {
  font-weight: 600;
  color: var(--fl-color-text-primary);
}
.collab-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--fl-color-text-placeholder, #c0c4cc);
}
.collab-dot.is-connected {
  background: var(--el-color-success, #67c23a);
}
.collab-dot.is-connecting {
  background: var(--el-color-warning, #e6a23c);
}
.collab-dot.is-error {
  background: var(--el-color-danger, #f56c6c);
}
.collab-editor {
  min-height: 320px;
  padding: 12px 14px;
  border: 1px solid var(--fl-color-border-light, #ebeef5);
  border-radius: 4px;
}
.collab-editor :deep(.collab-prosemirror) {
  min-height: 300px;
  outline: none;
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
}
.collab-editor :deep(.collab-prosemirror p) {
  margin: 0 0 0.5em;
}
.collab-peers {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.collab-peer {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.collab-peer__dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.collab-editor :deep(.collaboration-cursor__caret) {
  position: relative;
  margin-left: -1px;
  margin-right: -1px;
  border-left: 1px solid #0d0d0d;
  border-right: 1px solid #0d0d0d;
  word-break: normal;
  pointer-events: none;
}
.collab-editor :deep(.collaboration-cursor__label) {
  position: absolute;
  top: -1.4em;
  left: -1px;
  padding: 0.1rem 0.3rem;
  border-radius: 3px 3px 3px 0;
  color: #fff;
  font-size: 12px;
  font-style: normal;
  font-weight: 600;
  line-height: normal;
  white-space: nowrap;
  user-select: none;
}
</style>
