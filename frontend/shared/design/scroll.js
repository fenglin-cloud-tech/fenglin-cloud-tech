// 丰麟云枢 · 滚动位置恢复与返回栈辅助
// 1）桌面/移动浏览器前进后退：配合 vue-router 的 scrollBehavior 恢复保存的位置；
// 2）微应用内部视图切换：调用 saveScrollPosition / restoreScrollPosition 记忆容器滚动。
// 只处理滚动与焦点，不涉及路由定义、接口调用与业务逻辑。

const memory = new Map()

function storageKey(key) {
  return `fl.scroll.${key}`
}

/** 保存滚动位置：el 缺省为 window，key 建议用「路由 fullPath + 容器名」 */
export function saveScrollPosition(key, el = null) {
  const top = el ? el.scrollTop : window.scrollY || window.pageYOffset || 0
  memory.set(key, top)
  try {
    window.sessionStorage.setItem(storageKey(key), String(top))
  } catch {
    // 隐私模式忽略
  }
}

/** 读取滚动位置：内存优先，其次 sessionStorage（刷新/返回后仍可恢复） */
export function readScrollPosition(key) {
  if (memory.has(key)) {
    return memory.get(key)
  }
  try {
    const raw = window.sessionStorage.getItem(storageKey(key))
    return raw === null ? null : Number(raw)
  } catch {
    return null
  }
}

/**
 * 恢复滚动位置。页面内容通常异步渲染（微应用装载、列表请求），
 * 因此在 restoreDelay 内轮询等待内容高度足够后再定位。
 */
export function restoreScrollPosition(key, el = null, restoreDelay = 600) {
  const top = readScrollPosition(key)
  if (top === null || Number.isNaN(top)) {
    return Promise.resolve()
  }
  const target = el || window
  const deadline = Date.now() + restoreDelay

  return new Promise(resolve => {
    function attempt() {
      const max = el
        ? el.scrollHeight - el.clientHeight
        : document.documentElement.scrollHeight - window.innerHeight
      if (max >= top - 1) {
        if (el) {
          el.scrollTop = top
        } else {
          window.scrollTo({ top, behavior: 'auto' })
        }
        resolve()
        return
      }
      if (Date.now() >= deadline) {
        if (el) {
          el.scrollTop = top
        } else {
          window.scrollTo({ top, behavior: 'auto' })
        }
        resolve()
        return
      }
      requestAnimationFrame(attempt)
    }
    requestAnimationFrame(attempt)
  })
}

/**
 * vue-router scrollBehavior 工厂：前进后退恢复保存位置，新页面回到顶部，
 * 仅查询参数变化（如 ?tab=）时保持滚动不动，避免页签切换跳动。
 */
export function createScrollBehavior({ restoreDelay = 600 } = {}) {
  return async function scrollBehavior(to, from, savedPosition) {
    if (savedPosition) {
      const top = savedPosition.top ?? 0
      const deadline = Date.now() + restoreDelay
      while (Date.now() < deadline) {
        const max = document.documentElement.scrollHeight - window.innerHeight
        if (max >= top - 1) {
          break
        }
        await new Promise(resolve => requestAnimationFrame(resolve))
      }
      return savedPosition
    }
    if (to.path === from.path) {
      return {}
    }
    if (to.hash) {
      return { el: to.hash, top: 0, behavior: 'smooth' }
    }
    return { left: 0, top: 0 }
  }
}
