import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/vue'
import DispatchView from './DispatchView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'

function setup(permissions) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = {
    value: createApi({ mock: true, transport, userName: '车间主管' })
  }
  const permissionSet = createPermissionSet(permissions)
  const showToast = vi.fn()
  const result = render(DispatchView, {
    props: { permissionSet },
    global: {
      provide: {
        mom: { client, showToast, permissionSet, userName: '车间主管' }
      }
    }
  })
  return { ...result, showToast }
}

describe('工单派工视图', () => {
  it('渲染派工任务，写权限可完成派工并刷新状态', async () => {
    const { showToast } = setup(['mom:execution:read', 'mom:execution:write'])

    await waitFor(() => {
      expect(screen.getByText('WO-2026-1183')).toBeInTheDocument()
    })
    expect(screen.getAllByText('待派工').length).toBeGreaterThan(0)
    expect(screen.queryByText('派工入口已按权限收起')).not.toBeInTheDocument()

    const row = screen.getByText('WO-2026-1183').closest('tr')
    await fireEvent.click(within(row).getByRole('button', { name: '派工' }))

    expect(await screen.findByText('工单派工')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('选择班组'), 'B-01')
    await fireEvent.update(screen.getByLabelText('选择操作工'), '李芸')
    await fireEvent.click(screen.getByRole('button', { name: '确认派工' }))

    await waitFor(() => {
      expect(showToast).toHaveBeenCalledWith(expect.stringContaining('已派工'))
    })
    await waitFor(() => {
      const refreshed = screen.getByText('WO-2026-1183').closest('tr')
      expect(within(refreshed).getByText('李芸')).toBeInTheDocument()
      expect(within(refreshed).getAllByText('已派工').length).toBeGreaterThan(0)
    })
  })

  it('只读角色隐藏派工动作并显示权限说明', async () => {
    setup(['mom:execution:read'])

    await waitFor(() => {
      expect(screen.getByText('WO-2026-1183')).toBeInTheDocument()
    })
    expect(screen.getByText('派工入口已按权限收起')).toBeInTheDocument()
    expect(screen.queryAllByRole('button', { name: '派工' })).toHaveLength(0)
    expect(screen.getAllByText('只读').length).toBeGreaterThan(0)
  })
})
