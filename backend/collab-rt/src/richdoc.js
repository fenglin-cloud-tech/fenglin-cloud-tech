/**
 * RichDoc（与前端 packages/ui-admin/src/richDoc.ts 一致）与 ProseMirror JSON 的双向转换。
 *
 * RichDoc 是持久化格式，协同房间内用 ProseMirror/Yjs；这里只做结构映射，不做安全清洗：
 * 安全清洗仍在 Java 与前端渲染层完成，Node 不信任也不放大正文内容。
 */

const EMPTY_DOC = () => ({ version: 1, blocks: [{ type: 'paragraph', runs: [] }] })

function isList(type) {
  return type === 'bullet' || type === 'ordered'
}

function inlineFromRuns(runs) {
  const nodes = []
  for (const run of Array.isArray(runs) ? runs : []) {
    const text = String(run && run.text != null ? run.text : '')
    if (!text) continue
    const marks = []
    if (run.bold) marks.push({ type: 'bold' })
    if (run.italic) marks.push({ type: 'italic' })
    if (run.underline) marks.push({ type: 'underline' })
    if (run.href) marks.push({ type: 'link', attrs: { href: String(run.href) } })
    const parts = text.split('\n')
    parts.forEach((part, index) => {
      if (index > 0) nodes.push({ type: 'hardBreak' })
      if (part) {
        nodes.push(marks.length ? { type: 'text', text: part, marks } : { type: 'text', text: part })
      }
    })
  }
  return nodes
}

function paragraphFromRuns(runs) {
  const content = inlineFromRuns(runs)
  return content.length ? { type: 'paragraph', content } : { type: 'paragraph' }
}

function listNodeFromTree(nodes, ordered) {
  return {
    type: ordered ? 'orderedList' : 'bulletList',
    content: nodes.map((node) => {
      const content = [paragraphFromRuns(node.runs)]
      const children = listNodesFromTree(node.children || [])
      content.push(...children)
      return { type: 'listItem', content }
    }),
  }
}

function listNodesFromTree(tree) {
  const result = []
  let index = 0
  while (index < tree.length) {
    const type = tree[index].type
    let end = index
    while (end < tree.length && tree[end].type === type) end += 1
    result.push(listNodeFromTree(tree.slice(index, end), type === 'ordered'))
    index = end
  }
  return result
}

/** RichDoc 的扁平 level 列表还原成嵌套 Tiptap 列表（与前端 buildListTree 一致）。 */
function buildListTree(blocks) {
  const roots = []
  const stack = []
  for (const block of blocks) {
    const level = Math.min(Math.max(0, Number(block.level) || 0), stack.length)
    const node = { type: block.type, runs: block.runs || [], children: [] }
    if (level === 0 || !stack.length) {
      roots.push(node)
    } else {
      stack[level - 1].children.push(node)
    }
    stack.length = level
    stack.push(node)
  }
  return roots
}

function tableRow(cells, cellType) {
  return {
    type: 'tableRow',
    content: cells.map((cell) => ({
      type: cellType,
      content: [paragraphFromRuns(cell)],
    })),
  }
}

export function richDocToProseMirror(doc) {
  const blocks = doc && Array.isArray(doc.blocks) ? doc.blocks : []
  const content = []
  let index = 0
  while (index < blocks.length) {
    const block = blocks[index]
    if (!block || typeof block !== 'object') {
      index += 1
      continue
    }
    if (isList(block.type)) {
      let end = index
      while (end < blocks.length && isList(blocks[end] && blocks[end].type)) end += 1
      content.push(...listNodesFromTree(buildListTree(blocks.slice(index, end))))
      index = end
      continue
    }
    if (block.type === 'heading') {
      const level = Math.min(3, Math.max(1, Number(block.level) || 1))
      content.push({
        type: 'heading',
        attrs: { level },
        ...(inlineFromRuns(block.runs).length ? { content: inlineFromRuns(block.runs) } : {}),
      })
    } else if (block.type === 'quote') {
      content.push({ type: 'blockquote', content: [paragraphFromRuns(block.runs)] })
    } else if (block.type === 'code') {
      const text = (block.runs || []).map((run) => String(run.text ?? '')).join('')
      content.push(text ? { type: 'codeBlock', content: [{ type: 'text', text }] } : { type: 'codeBlock' })
    } else if (block.type === 'table' && block.table) {
      const header = Array.isArray(block.table.header) ? block.table.header : []
      const rows = Array.isArray(block.table.rows) ? block.table.rows : []
      const tableContent = [tableRow(header, 'tableHeader')]
      for (const row of rows) {
        if (Array.isArray(row)) tableContent.push(tableRow(row, 'tableCell'))
      }
      content.push({ type: 'table', content: tableContent })
    } else if (block.type === 'image' && block.fileId) {
      content.push({
        type: 'image',
        attrs: {
          src: '',
          alt: '文档图片',
          title: null,
          fileId: String(block.fileId),
          width: Math.max(1, Math.trunc(Number(block.width) || 1)),
          height: Math.max(1, Math.trunc(Number(block.height) || 1)),
        },
      })
    } else {
      const paragraph = paragraphFromRuns(block.runs)
      content.push(paragraph)
    }
    index += 1
  }
  return { type: 'doc', content: content.length ? content : [{ type: 'paragraph' }] }
}

function marksToRun(node) {
  const run = { text: String(node.text ?? '') }
  for (const mark of Array.isArray(node.marks) ? node.marks : []) {
    if (mark.type === 'bold') run.bold = true
    else if (mark.type === 'italic') run.italic = true
    else if (mark.type === 'underline') run.underline = true
    else if (mark.type === 'link' && mark.attrs && mark.attrs.href) run.href = String(mark.attrs.href)
  }
  return run
}

function pushRun(runs, run) {
  if (!run.text) return
  const last = runs[runs.length - 1]
  if (last && last.bold === run.bold && last.italic === run.italic
      && last.underline === run.underline && last.href === run.href) {
    last.text += run.text
  } else {
    runs.push(run)
  }
}

function runsFromInline(nodes) {
  const runs = []
  for (const node of Array.isArray(nodes) ? nodes : []) {
    if (!node || typeof node !== 'object') continue
    if (node.type === 'hardBreak') {
      pushRun(runs, { text: '\n' })
    } else if (node.type === 'text') {
      pushRun(runs, marksToRun(node))
    } else if (Array.isArray(node.content)) {
      for (const run of runsFromInline(node.content)) pushRun(runs, run)
    }
  }
  return runs
}

function textOf(node) {
  if (!node) return ''
  if (node.type === 'text') return String(node.text ?? '')
  if (node.type === 'hardBreak') return '\n'
  return (node.content || []).map(textOf).join('')
}

function runsFromBlocks(nodes) {
  const runs = []
  for (const node of Array.isArray(nodes) ? nodes : []) {
    if (!node) continue
    if (node.type === 'paragraph' || node.type === 'heading') {
      if (runs.length) pushRun(runs, { text: '\n' })
      for (const run of runsFromInline(node.content)) pushRun(runs, run)
    } else if (Array.isArray(node.content)) {
      if (runs.length) pushRun(runs, { text: '\n' })
      for (const run of runsFromBlocks(node.content)) pushRun(runs, run)
    }
  }
  return runs
}

function cellRuns(cell) {
  return runsFromBlocks(cell && cell.content)
}

function tableToBlock(node) {
  const rows = (node.content || []).filter((row) => row && row.type === 'tableRow')
  if (!rows.length) return null
  const headerRow = rows[0]
  const header = (headerRow.content || []).map(cellRuns)
  const body = rows.slice(1).map((row) => (row.content || []).map(cellRuns))
  return { type: 'table', runs: [], table: { header, rows: body } }
}

function blocksFromNodes(nodes, level, out) {
  for (const node of Array.isArray(nodes) ? nodes : []) {
    if (!node || typeof node !== 'object') continue
    if (node.type === 'paragraph') {
      out.push({ type: 'paragraph', runs: runsFromInline(node.content) })
    } else if (node.type === 'heading') {
      out.push({
        type: 'heading',
        level: Math.min(3, Math.max(1, Number(node.attrs && node.attrs.level) || 1)),
        runs: runsFromInline(node.content),
      })
    } else if (node.type === 'bulletList' || node.type === 'orderedList') {
      const type = node.type === 'orderedList' ? 'ordered' : 'bullet'
      for (const item of node.content || []) {
        if (!item || item.type !== 'listItem') continue
        const children = item.content || []
        const nestedBlocks = []
        const inlineBlocks = []
        for (const child of children) {
          if (child && (child.type === 'bulletList' || child.type === 'orderedList')) {
            nestedBlocks.push(child)
          } else {
            inlineBlocks.push(child)
          }
        }
        out.push({ type, level, runs: runsFromBlocks(inlineBlocks) })
        for (const nested of nestedBlocks) blocksFromNodes([nested], level + 1, out)
      }
    } else if (node.type === 'blockquote') {
      const paragraphs = (node.content || []).filter((child) => child && child.type === 'paragraph')
      if (!paragraphs.length) {
        out.push({ type: 'quote', runs: runsFromBlocks(node.content) })
      } else {
        for (const child of paragraphs) out.push({ type: 'quote', runs: runsFromInline(child.content) })
      }
    } else if (node.type === 'codeBlock') {
      out.push({ type: 'code', runs: [{ text: textOf(node) }] })
    } else if (node.type === 'table') {
      const table = tableToBlock(node)
      if (table) out.push(table)
    } else if (node.type === 'image') {
      const attrs = node.attrs || {}
      if (attrs.fileId) {
        out.push({
          type: 'image',
          runs: [],
          fileId: String(attrs.fileId),
          width: Math.max(1, Math.trunc(Number(attrs.width) || 1)),
          height: Math.max(1, Math.trunc(Number(attrs.height) || 1)),
        })
      }
    } else if (node.type === 'hardBreak') {
      out.push({ type: 'paragraph', runs: [{ text: '\n' }] })
    } else if (Array.isArray(node.content)) {
      blocksFromNodes(node.content, level, out)
    }
  }
}

export function proseMirrorToRichDoc(doc) {
  const out = []
  blocksFromNodes(doc && doc.content, 0, out)
  const blocks = out.filter((block) => block.type === 'table' || block.type === 'image'
    || block.type === 'paragraph' || (block.runs && block.runs.length))
  return { version: 1, blocks: blocks.length ? blocks : EMPTY_DOC().blocks }
}
