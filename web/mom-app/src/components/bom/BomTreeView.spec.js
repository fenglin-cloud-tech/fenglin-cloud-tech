import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import BomTreeView from './BomTreeView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'
import { MOM_PERMISSIONS } from '../../constants'

function setup() {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = {
    value: createApi({
      mock: true,
      transport,
      userName: '沈砚'
    })
  }
  const showToast = vi.fn()
  render(BomTreeView, {
    props: {
      permissionSet: createPermissionSet([MOM_PERMISSIONS.BOM_READ]),
      initialBomId: 'bom_1001'
    },
    global: {
      provide: {
        mom: { client, showToast, permissionSet: createPermissionSet([MOM_PERMISSIONS.BOM_READ]), userName: '沈砚' }
      }
    }
  })
}

describe('BOM 多级结构视图', () => {
  it('递归渲染多级物料、替代料与损耗，并支持收起子项', async () => {
    setup()

    await waitFor(() => {
      expect(screen.getAllByTestId('bom-tree-node')).toHaveLength(14)
    })
    expect(screen.getByText('智能计量终端 FLM-200 总成')).toBeInTheDocument()
    expect(screen.getByText('IC-MCU-32F')).toBeInTheDocument()
    expect(screen.getByText('IC-MCU-32G')).toBeInTheDocument()
    expect(screen.getAllByText('单层损耗量合计').length).toBeGreaterThan(0)

    fireEvent.click(screen.getAllByRole('button', { name: '收起子项' })[0])
    await waitFor(() => {
      expect(screen.queryByText('IC-MCU-32F')).not.toBeInTheDocument()
    })
  })
})
