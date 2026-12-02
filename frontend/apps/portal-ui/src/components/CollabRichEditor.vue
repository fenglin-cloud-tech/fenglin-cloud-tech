<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { Editor } from '@tiptap/vue-3'
import { mergeAttributes } from '@tiptap/core'
import StarterKit from '@tiptap/starter-kit'
import Underline from '@tiptap/extension-underline'
import Link from '@tiptap/extension-link'
import Image from '@tiptap/extension-image'
import Table from '@tiptap/extension-table'
import TableRow from '@tiptap/extension-table-row'
import TableHeader from '@tiptap/extension-table-header'
import TableCell from '@tiptap/extension-table-cell'
import Collaboration from '@tiptap/extension-collaboration'
import CollaborationCursor from '@tiptap/extension-collaboration-cursor'
import { HocuspocusProvider } from '@hocuspocus/provider'
import * as Y from 'yjs'
import { ElMessage } from 'element-plus'
import { collabApi } from '@fenglin/api-client'
import { sanitizeHref } from '@fenglin/ui-admin'
import { describeError } from '@/utils/error'
import CollabTitleBar from '@/components/CollabTitleBar.vue'

/**
 * COL-07 二期：富文本 Tiptap + Yjs 协同编辑。
 * 持久化仍是 RichDoc JSON；服务端负责 RichDoc ↔ ProseMirror 转换，
 * 图片只同步 fileId/宽高，src 由页面按短期 asset_token 解析。
 */
const props = defineProps<{
  docId: string
  tenantId: string
  userName?: string
  resolveImage?: (fileId: string) => string | undefined
  uploadImage?: (file: File) => Promise<{ fileId: string; width: number; height: number; url: string }>
}>()

const MAX_IMAGE_BYTES = 10 * 1024 * 1024

const host = ref<HTMLElement | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const editor = shallowRef<Editor | null>(null)
const provider = shallowRef<HocuspocusProvider | null>(null)
const ydocRef = shallowRef<Y.Doc | null>(null)
const status = ref<'connecting' | 'connected' | 'disconnected' | 'error'>('connecting')
const role = ref<'EDITOR' | 'VIEWER'>('VIEWER')
const error = ref('')
const peerCount = ref(1)
type CollabPeer = { clientId: number; name: string; color: string }
const peers = ref<CollabPeer[]>([])
const CURSOR_COLORS = ['#f56c6c', '#e6a23c', '#67c23a', '#409eff', '#9b59b6', '#16a085']
const localUser = {
  name: props.userName || '协作者',
  color: CURSOR_COLORS[Math.floor(Math.random() * CURSOR_COLORS.length)],
}
const linkUrl = ref('')
const uploading = ref(false)

const readonly = computed(() => role.value !== 'EDITOR')
const statusText = computed(() => {
  if (status.value === 'connected') return '实时协同已连接'
  if (status.value === 'connecting') return '正在连接实时协同…'
  if (status.value === 'error') return '实时协同不可用'
  return '实时协同已断开，正在重连…'
})

let awarenessHandler: (() => void) | null = null

function buildImageExtension() {
  return Image.extend({
    addAttributes() {
      return {
        ...this.parent?.(),
        fileId: {
          default: null,
          parseHTML: (element) => element.getAttribute('data-image-id'),
          renderHTML: (attributes) =>
            attributes.fileId ? { 'data-image-id': String(attributes.fileId) } : {},
        },
        width: {
          default: null,
          parseHTML: (element) => Number(element.getAttribute('data-image-width')) || null,
          renderHTML: (attributes) => (attributes.width ? { width: attributes.width } : {}),
        },
        height: {
          default: null,
          parseHTML: (element) => Number(element.getAttribute('data-image-height')) || null,
          renderHTML: (attributes) => (attributes.height ? { height: attributes.height } : {}),
        },
      }
    },
    renderHTML({ HTMLAttributes }) {
      const fileId = String(HTMLAttributes.fileId ?? '')
      const src = (fileId && props.resolveImage?.(fileId)) || HTMLAttributes.src || ''
      return [
        'img',
        mergeAttributes(this.options.HTMLAttributes, HTMLAttributes, {
          src,
          alt: '文档图片',
          'data-image-id': fileId,
        }),
      ]
    },
  }).configure({ inline: false, allowBase64: false })
}

function chain() {
  return editor.value?.chain().focus()
}

function applyLink() {
  const href = sanitizeHref(linkUrl.value)
  if (!href) {
    ElMessage.error('仅支持 http/https/mailto 链接')
    return
  }
  chain()?.extendMarkRange('link').setLink({ href }).run()
  linkUrl.value = ''
}

function chooseImage() {
  if (!props.uploadImage || uploading.value) return
  fileInput.value?.click()
}

async function onImagePicked(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || !props.uploadImage) return
  if (file.size > MAX_IMAGE_BYTES) {
    ElMessage.error(`图片超过 10 MB 上限（${file.size} 字节）`)
    return
  }
  uploading.value = true
  try {
    const image = await props.uploadImage(file)
    chain()?.insertContent({
      type: 'image',
      attrs: {
        src: '',
        fileId: image.fileId,
        width: image.width,
        height: image.height,
      },
    }).run()
  } catch (err) {
    ElMessage.error(err instanceof Error && err.message ? err.message : '图片上传失败')
  } finally {
    uploading.value = false
  }
}

onMounted(async () => {
  try {
    const ticket = await collabApi.docs.rtTicket(props.docId, 'PORTAL')
    role.value = ticket.role
    const ydoc = new Y.Doc()
    ydocRef.value = ydoc
    const url = `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}/ws/collab/v1/rt`
    const p = new HocuspocusProvider({
      url,
      name: `${props.tenantId}_${props.docId}`,
      token: () => collabApi.docs.rtTicket(props.docId, 'PORTAL').then((fresh) => fresh.ticket),
      document: ydoc,
      onStatus: ({ status: next }) => {
        status.value = next === 'connected' ? 'connected' : next === 'connecting' ? 'connecting' : 'disconnected'
      },
      onAuthenticationFailed: ({ reason: why }) => {
        status.value = 'error'
        error.value = `实时协同鉴权失败：${why}`
        role.value = 'VIEWER'
        editor.value?.setEditable(false)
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
        StarterKit.configure({
          history: false,
          horizontalRule: false,
          dropcursor: false,
          gapcursor: false,
        }),
        Underline,
        Link.configure({ openOnClick: false, autolink: true, linkOnPaste: true }),
        buildImageExtension(),
        Table.configure({ resizable: false }),
        TableRow,
        TableHeader,
        TableCell,
        Collaboration.configure({ document: ydoc }),
        CollaborationCursor.configure({ provider: p, user: localUser }),
      ],
      editorProps: {
        attributes: {
          class: 'collab-rich__body',
          'aria-label': '协同编辑富文本正文',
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
  <div class="collab-rich">
    <div class="collab-bar">
      <span class="collab-dot" :class="`is-${status}`"></span>
      <span class="collab-status">{{ statusText }}</span>
      <el-tag size="small" :type="readonly ? 'info' : 'success'">{{ readonly ? 'VIEWER' : 'EDITOR' }}</el-tag>
      <span class="fl-muted">{{ readonly ? '当前为只读' : '可编辑' }}</span>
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

    <div v-if="!readonly" class="rich-toolbar">
      <el-button size="small" @mousedown.prevent="chain()?.setParagraph().run()">正文</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleHeading({ level: 1 }).run()">H1</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleHeading({ level: 2 }).run()">H2</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleHeading({ level: 3 }).run()">H3</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleBold().run()"><b>B</b></el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleItalic().run()"><i>I</i></el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleUnderline().run()"><u>U</u></el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleBulletList().run()">无序列表</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleOrderedList().run()">有序列表</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleBlockquote().run()">引用</el-button>
      <el-button size="small" @mousedown.prevent="chain()?.toggleCodeBlock().run()">代码块</el-button>
      <el-button
        size="small"
        @mousedown.prevent="chain()?.insertTable({ rows: 3, cols: 3, withHeaderRow: true }).run()"
      >
        插入表格
      </el-button>
      <el-button v-if="uploadImage" size="small" :loading="uploading" @mousedown.prevent="chooseImage">
        插入图片
      </el-button>
      <input ref="fileInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onImagePicked" />
      <el-input
        v-model="linkUrl"
        class="rich-link-input"
        size="small"
        placeholder="https:// 或 mailto:"
        clearable
        @keyup.enter="applyLink"
      />
      <el-button size="small" @mousedown.prevent="applyLink">链接</el-button>
      <el-button v-if="editor?.isActive('link')" size="small" @mousedown.prevent="chain()?.unsetLink().run()">
        取消链接
      </el-button>
    </div>

    <div ref="host" class="collab-rich__host"></div>
  </div>
</template>

<style scoped>
.collab-rich {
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
.rich-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding: 8px;
  border: 1px solid var(--fl-color-border-light, #ebeef5);
  border-bottom: none;
  border-radius: 4px 4px 0 0;
  background: var(--fl-color-fill-light, #fafafa);
}
.rich-link-input {
  width: 200px;
}
.collab-rich__host {
  min-height: 360px;
  padding: 12px 14px;
  border: 1px solid var(--fl-color-border-light, #ebeef5);
  border-radius: 0 0 4px 4px;
}
.collab-rich__host :deep(.collab-rich__body) {
  min-height: 340px;
  outline: none;
  line-height: 1.75;
  word-break: break-word;
}
.collab-rich__host :deep(.collab-rich__body p) {
  margin: 0 0 0.5em;
}
.collab-rich__host :deep(.collab-rich__body h1),
.collab-rich__host :deep(.collab-rich__body h2),
.collab-rich__host :deep(.collab-rich__body h3) {
  margin: 14px 0 8px;
  font-weight: 600;
}
.collab-rich__host :deep(.collab-rich__body ul),
.collab-rich__host :deep(.collab-rich__body ol) {
  padding-left: 22px;
  margin: 0 0 8px;
}
.collab-rich__host :deep(.collab-rich__body blockquote) {
  border-left: 3px solid var(--fl-color-border-light, #dcdfe6);
  color: var(--fl-color-text-secondary, #606266);
  padding-left: 12px;
  margin: 0 0 8px;
}
.collab-rich__host :deep(.collab-rich__body pre) {
  background: var(--fl-color-fill-light, #f5f7fa);
  border-radius: 4px;
  padding: 10px 12px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  white-space: pre-wrap;
}
.collab-rich__host :deep(.collab-rich__body table) {
  border-collapse: collapse;
  width: 100%;
  margin: 8px 0;
}
.collab-rich__host :deep(.collab-rich__body th),
.collab-rich__host :deep(.collab-rich__body td) {
  border: 1px solid var(--fl-color-border-light, #dcdfe6);
  padding: 6px 10px;
  min-width: 60px;
  text-align: left;
  vertical-align: top;
}
.collab-rich__host :deep(.collab-rich__body th) {
  background: var(--fl-color-fill-light, #f5f7fa);
  font-weight: 600;
}
.collab-rich__host :deep(.collab-rich__body img) {
  display: block;
  max-width: 100%;
  height: auto;
  margin: 8px 0;
  border-radius: 4px;
}
.collab-rich__host :deep(.collab-rich__body a) {
  color: var(--fl-color-primary, #409eff);
  text-decoration: underline;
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
.collab-rich__host :deep(.collaboration-cursor__caret) {
  position: relative;
  margin-left: -1px;
  margin-right: -1px;
  border-left: 1px solid #0d0d0d;
  border-right: 1px solid #0d0d0d;
  word-break: normal;
  pointer-events: none;
}
.collab-rich__host :deep(.collaboration-cursor__label) {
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
