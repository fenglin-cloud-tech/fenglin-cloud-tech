import fs from 'node:fs'
import path from 'node:path'

/**
 * Element Plus 分包策略（三个前端应用共用）。
 *
 * 背景：`app.use(ElementPlus)` 会把整包打进首屏入口 chunk（约 950KB）。
 * 这里按组件依赖层级切成 4 组：
 *   level 0        → ep-part-0
 *   level 1        → ep-part-1
 *   level 2 ~ 3    → ep-part-2
 *   level >= 4     → ep-part-3
 * 依赖边只会指向更低 level，因此跨 chunk 方向单一，不会产生循环 chunk。
 * 根入口（index/component 等全量导出）单独成 ep-entry，共享工具收进 ep-core。
 */
export function elementPlusManualChunks(id) {
  if (!id.includes('element-plus')) return undefined
  if (/element-plus[\\/]es[\\/](index|component|defaults|make-installer|plugin|version|locales)\.mjs$/.test(id)) {
    return 'ep-entry'
  }
  const component = id.match(/element-plus[\\/]es[\\/]components[\\/]([^\\/]+)/)
  if (!component) return 'ep-core'
  const level = componentLevels().get(component[1])
  if (level === undefined) return 'ep-part-2'
  return `ep-part-${bucket(level)}`
}

function bucket(level) {
  if (level <= 0) return 0
  if (level === 1) return 1
  if (level <= 3) return 2
  return 3
}

let levels

function componentLevels() {
  if (levels) return levels
  levels = new Map()
  const base = path.resolve(process.cwd(), 'node_modules/element-plus/es/components')
  if (!fs.existsSync(base)) return levels
  const dirs = fs.readdirSync(base, { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => entry.name)
  const known = new Set(dirs)
  const deps = new Map()
  for (const dir of dirs) {
    const edges = new Set()
    const walk = (current) => {
      for (const entry of fs.readdirSync(current, { withFileTypes: true })) {
        const full = path.join(current, entry.name)
        if (entry.isDirectory()) {
          walk(full)
        } else if (entry.name.endsWith('.mjs')) {
          const text = fs.readFileSync(full, 'utf8')
          for (const match of text.matchAll(/from '\.\.\/\.\.\/(?:\.\.\/)?([a-z0-9-]+)\//g)) {
            if (known.has(match[1]) && match[1] !== dir) edges.add(match[1])
          }
        }
      }
    }
    walk(path.join(base, dir))
    deps.set(dir, edges)
  }
  const resolveLevel = (dir, stack = new Set()) => {
    if (levels.has(dir)) return levels.get(dir)
    if (stack.has(dir)) return 0
    stack.add(dir)
    let level = 0
    for (const dep of deps.get(dir) ?? []) level = Math.max(level, resolveLevel(dep, stack) + 1)
    stack.delete(dir)
    levels.set(dir, level)
    return level
  }
  for (const dir of dirs) resolveLevel(dir)
  return levels
}
