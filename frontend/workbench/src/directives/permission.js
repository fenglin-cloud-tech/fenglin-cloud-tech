import { hasPermission } from '../store'

/**
 * 按钮级权限指令。
 *
 * <p>用法：{@code v-permission="'workbench:message:write'"} 或
 * {@code v-permission="['a', 'b']"}（任一满足即渲染）；{@code v-permission:all="['a','b']"}
 * 表示全部满足。无权限时元素在挂载阶段直接从 DOM 移除，等价于模板里的 v-if 判断，
 * 但可复用且避免"先渲染再点击才 403"。</p>
 *
 * <p>说明：指令只做展示控制，服务端仍以 {@code @RequirePermission} 做最终鉴权（纵深防御）。</p>
 */
function toList(value) {
  if (Array.isArray(value)) {
    return value.filter(item => typeof item === 'string' && item)
  }
  return typeof value === 'string' && value ? [value] : []
}

export function isGranted(value, mode) {
  const required = toList(value)
  if (!required.length) {
    return true
  }
  return mode === 'all'
    ? required.every(permission => hasPermission(permission))
    : required.some(permission => hasPermission(permission))
}

export const permission = {
  mounted(el, binding) {
    if (!isGranted(binding.value, binding.arg)) {
      el.parentNode?.removeChild(el)
    }
  }
}

export default permission
