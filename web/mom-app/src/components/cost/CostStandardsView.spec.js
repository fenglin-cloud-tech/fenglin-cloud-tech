import { describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/vue'
import CostStandardsView from './CostStandardsView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'

function setup(permissions) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = { value: createApi({ mock: true, transport, userName: '成本会计' }) }
  const permissionSet = createPermissionSet(permissions)
  render(CostStandardsView, {
    props: { permissionSet },
    global: {
      provide: {
        mom: { client, showToast: vi.fn(), permissionSet, userName: '成本会计' }
      }
    }
  })
}

describe('标准成本与版本视图', () => {
  it('只读角色可查看版本与料工费构成，发布入口收起并说明权限', async () => {
    setup(['mom:cost:read'])
    await waitFor(() => {
      expect(screen.getAllByText(/CS-202612-/).length).toBeGreaterThan(0)
    })
    expect(screen.getAllByText('已发布').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/料 ¥/).length).toBeGreaterThan(0)
    expect(screen.getByText('标准成本维护入口已按权限收起')).toBeInTheDocument()
    expect(screen.getAllByText(/mom:cost:run/).length).toBeGreaterThan(0)
    expect(screen.queryByText('发布')).not.toBeInTheDocument()
  })

  it('成本会计可对草稿版本发起发布', async () => {
    setup(['mom:cost:read', 'mom:cost:run'])
    await waitFor(() => {
      expect(screen.getAllByText(/CS-202612-/).length).toBeGreaterThan(0)
    })
    expect(screen.getAllByText('发布').length).toBeGreaterThan(0)
  })
})
