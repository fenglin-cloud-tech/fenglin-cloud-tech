import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import CostRollupView from './CostRollupView.vue'
import CostCollectView from './CostCollectView.vue'
import CostSettleView from './CostSettleView.vue'
import CostVarianceView from './CostVarianceView.vue'
import CostRestorationView from './CostRestorationView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'
import { MOM_PERMISSIONS } from '../../constants'

function setup(component) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = { value: createApi({ mock: true, transport, userName: '成本会计' }) }
  const permissionSet = createPermissionSet([
    MOM_PERMISSIONS.COST_READ,
    MOM_PERMISSIONS.COST_RUN,
    MOM_PERMISSIONS.BOM_READ
  ])
  render(component, {
    props: { permissionSet },
    global: {
      provide: {
        mom: { client, showToast: vi.fn(), permissionSet, userName: '成本会计' }
      }
    }
  })
}

describe('成本核算各页签', () => {
  it('BOM 逐层卷积加载 BOM 结构并可执行卷积', async () => {
    setup(CostRollupView)
    await waitFor(() => {
      expect(screen.getByText(/BOM-2026-0001/)).toBeInTheDocument()
    })
    await fireEvent.click(screen.getByText('执行卷积'))
    await waitFor(() => {
      expect(screen.getByText(/CS-202612-FG-FLM-200-V3/)).toBeInTheDocument()
    })
    expect(screen.getAllByText('材料成本').length).toBeGreaterThan(0)
  })

  it('料工费归集展示归集单与要素汇总', async () => {
    setup(CostCollectView)
    await waitFor(() => {
      expect(screen.getAllByText(/CC-/).length).toBeGreaterThan(0)
    })
    expect(screen.getByText('归集金额')).toBeInTheDocument()
    expect(screen.getAllByText('材料成本').length).toBeGreaterThan(0)
  })

  it('在制与完工结转展示批次、工单结算与在制余额', async () => {
    setup(CostSettleView)
    await waitFor(() => {
      expect(screen.getByText('CR-202612-01')).toBeInTheDocument()
    })
    expect(screen.getAllByText('已结转').length).toBeGreaterThan(0)
    expect(screen.getByText('在制余额')).toBeInTheDocument()
  })

  it('价差量差展示六类差异与有利不利性质', async () => {
    setup(CostVarianceView)
    await waitFor(() => {
      expect(screen.getByText('材料价差')).toBeInTheDocument()
    })
    expect(screen.getByText('材料量差')).toBeInTheDocument()
    expect(screen.getAllByText('有利').length + screen.getAllByText('不利').length)
      .toBeGreaterThan(0)
  })

  it('成本还原按层级展开到组件与工序', async () => {
    setup(CostRestorationView)
    await waitFor(() => {
      expect(screen.getByText('成本还原层级')).toBeInTheDocument()
      expect(screen.getAllByText(/第 \d+ 层/).length).toBeGreaterThan(1)
    })
    expect(screen.getAllByText('FG-FLM-200').length).toBeGreaterThan(0)
  })
})
