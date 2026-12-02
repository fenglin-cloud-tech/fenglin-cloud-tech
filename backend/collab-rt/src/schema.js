import { getSchema } from '@tiptap/core'
import StarterKit from '@tiptap/starter-kit'
import Underline from '@tiptap/extension-underline'
import Link from '@tiptap/extension-link'
import Image from '@tiptap/extension-image'
import Table from '@tiptap/extension-table'
import TableRow from '@tiptap/extension-table-row'
import TableHeader from '@tiptap/extension-table-header'
import TableCell from '@tiptap/extension-table-cell'

/**
 * 服务端 ProseMirror schema 必须与前端富文本编辑器一致，
 * 否则 y-prosemirror 在房间加载/写回时会丢节点或直接报错。
 * 图片只保留 fileId/宽高，src 由前端按短期 asset_token 解析，不进入持久化正文。
 */
export const CollabImage = Image.extend({
  addAttributes() {
    return {
      ...this.parent?.(),
      fileId: { default: null },
      width: { default: null },
      height: { default: null },
    }
  },
})

export const schema = getSchema([
  StarterKit.configure({
    history: false,
    horizontalRule: false,
    dropcursor: false,
    gapcursor: false,
  }),
  Underline,
  Link.configure({ openOnClick: false }),
  CollabImage.configure({ inline: false, allowBase64: false }),
  Table.configure({ resizable: false }),
  TableRow,
  TableHeader,
  TableCell,
])
