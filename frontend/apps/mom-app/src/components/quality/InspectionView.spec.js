import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/vue'
import InspectionView from './InspectionView.vue'
import { createApi } from '../../api'
import { createMockTransport } from '../../mock/transport'
import { createSeed } from '../../mock/data'
import { createPermissionSet } from '../../permissions'

function setup(permissions) {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  const client = {
    value: createApi({ mock: true, transport, userName: '陈嘉禾' })
  }
  const permissionSet = createPermissionSet(permissions)
  const showToast = vi.fn()
  render(InspectionView, {
    props: { permissionSet },
    global: {
      provide: {
        mom: { client, showToast, permissionSet, userName: '陈嘉禾' }
      }
    }
  })
  return { showToast }
}

describe('质量检验单视图', () => {
  it('只读角色可查看检验项，但隐藏判定并说明权限要求', async () => {
    setup(['mom:quality:read'])

    await waitFor(() => {
      expect(screen.getByText('IQC-20261218-01')).toBeInTheDocument()
    })
    expect(screen.getByText('检验判定入口已按权限收起')).toBeInTheDocument()
    expect(screen.queryAllByRole('button', { name: '判定' })).toHaveLength(0)

    await fireEvent.click(screen.getByText('IQC-20261218-01'))
    expect((await screen.findAllByText('检验项')).length).toBeGreaterThan(0)
    expect(screen.getByText('引脚共面性')).toBeInTheDocument()
    expect(within(document.querySelector('.mom-drawer')).getByText(/mom:quality:write/)).toBeInTheDocument()
  })

  it('质量写权限可打开抽样判定并完成 PASS 判定', async () => {
    const { showToast } = setup(['mom:quality:read', 'mom:quality:write'])

    await waitFor(() => {
      expect(screen.getByText('IQC-20261218-01')).toBeInTheDocument()
    })
    const row = screen.getByText('IQC-20261218-01').closest('tr')
    await fireEvent.click(within(row).getByRole('button', { name: '判定' }))

    const judgeButton = await screen.findByRole('button', { name: '抽样判定' })
    await fireEvent.click(judgeButton)

    expect(await screen.findByText('抽样判定', { selector: 'h2' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '提交判定' }))

    await waitFor(() => {
      expect(showToast).toHaveBeenCalledWith(expect.stringContaining('判定完成'))
    })
    await waitFor(() => {
      const refreshed = screen.getAllByText('IQC-20261218-01')
        .map(node => node.closest('tr'))
        .find(Boolean)
      expect(within(refreshed).getByText('合格')).toBeInTheDocument()
    })
  })
})
