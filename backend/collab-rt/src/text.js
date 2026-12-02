import * as Y from 'yjs'

const FIELD = 'default'

/**
 * 存量纯文本文档惰性转换：按行拆成段落，写入 Tiptap 协同使用的 Y.XmlFragment。
 * 只做纯文本最小闭环，不引入富文本 schema，内容与换行保持原样。
 */
export function seedFragmentFromPlainText(doc, text) {
  const fragment = doc.getXmlFragment(FIELD)
  const lines = String(text ?? '').split('\n')
  doc.transact(() => {
    fragment.delete(0, fragment.length)
    for (const line of lines) {
      const paragraph = new Y.XmlElement('paragraph')
      const xmlText = new Y.XmlText()
      if (line.length > 0) {
        xmlText.insert(0, line)
      }
      paragraph.insert(0, [xmlText])
      fragment.insert(fragment.length, [paragraph])
    }
  })
}

/** 从 Y.XmlFragment 还原纯文本：顶层段落以换行分隔，行内节点直接拼接。 */
export function fragmentToPlainText(doc) {
  const fragment = doc.getXmlFragment(FIELD)
  return fragment.toArray().map(nodeToText).join('\n')
}

function nodeToText(node) {
  if (node instanceof Y.XmlText) {
    return node.toString()
  }
  if (node instanceof Y.XmlElement) {
    if (node.nodeName === 'hardBreak') {
      return '\n'
    }
    return node.toArray().map(nodeToText).join('')
  }
  return ''
}
